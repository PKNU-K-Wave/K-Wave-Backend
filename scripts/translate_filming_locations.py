"""작품 촬영지의 장소 이름·장면 설명(한국어)을 Gemini API 로 en/ja/zh 번역해 번역 CSV 로 저장한다 (#173).

사용법:
    python scripts/translate_filming_locations.py <K-Wave-Data 경로> [--limit N] [--dry-run]
입력:
    K-Video/k_video_filming_location.csv  (scripts/build_filming_locations.py 가 만든 촬영지 목록)
    K-Video/k_video_translation.csv       작품 제목 공식 번역 (번역 문맥과 제목 표기 통일용)
출력:
    K-Video/k_video_filming_location_translation.csv
        (tmdb_id, place_name, language, name, region, scene, source=machine)
        region 은 Gemini 를 부르지 않고 build_filming_locations.REGIONS 표에서 채운다

준비: 환경변수 GEMINI_API_KEY 에 키를 넣는다. 키를 코드나 git 에 넣지 않는다.
      모델은 GEMINI_MODEL(기본 gemini-3-flash-preview).
동작:
    - 출력 CSV 에 이미 있는 (작품, 장소, 언어)는 다시 저장하지 않는다. 다시 실행하면 빠진 것만 이어서 한다.
    - 번역문에 한글이 한 글자라도 남으면 덜 된 번역으로 보고 저장하지 않는다.
    - --dry-run 은 Gemini 를 부르지 않고 번역할 곳 수와 호출 횟수만 보여 준다.
파이썬 표준 라이브러리만 쓴다.
"""

import csv
import importlib.util
import json
import os
import pathlib
import re
import sys
import time
import urllib.error
import urllib.request

_spec = importlib.util.spec_from_file_location(
    "build_filming_locations", pathlib.Path(__file__).with_name("build_filming_locations.py"))
build = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(build)

API_URL = "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
DEFAULT_MODEL = "gemini-3-flash-preview"
LANGUAGES = ("en", "ja", "zh")
BATCH_SIZE = 20
REQUEST_INTERVAL_SECONDS = 7
MAX_ATTEMPTS = 5
OUTPUT_HEADER = ["tmdb_id", "place_name", "language", "name", "region", "scene", "source"]
HANGUL = re.compile("[가-힣]")

INSTRUCTIONS = """You translate Korean filming locations of Korean films and TV dramas for foreign fans on a K-culture
site. For each item, give the place name and the short scene description in English (en), Japanese (ja) and
Simplified Chinese (zh).

Place name ("place"):
- Use the official or commonly used name in that language (e.g. Gyeongbokgung Palace, 景福宮, 景福宫).
- "english_hint" is an English name from the Korea Tourism Organization when present. Use it for en if it names the
  same place; drop extra words in brackets. If it is empty, romanize Korean names with Revised Romanization and
  translate generic words (공원 → Park, 해수욕장 → Beach, 대학교 → University, 역 → Station).
- Keep shop and brand names as they are known (e.g. Starbucks); romanize unknown shop names.
- Keep it short: the name only, no city or explanation.

Scene ("scene"):
- Translate faithfully as one short phrase or sentence. Do not add, drop or explain content.
- Titles of works: use the title given for that language in "title" when present.
- Character names: use the official localized name if well known; otherwise romanize (e.g. Na Hee-do).
- Episode numbers: "3화" → "Episode 3" / "第3話" / "第3集".

zh must be Simplified Chinese. Never leave Korean (Hangul) text in any field.
Return a JSON array with one object per input item:
{"id": <same id>, "name_en": "...", "name_ja": "...", "name_zh": "...", "scene_en": "...", "scene_ja": "...", "scene_zh": "..."}"""

FIELDS = [f"{kind}_{lang}" for kind in ("name", "scene") for lang in LANGUAGES]
RESPONSE_SCHEMA = {
    "type": "ARRAY",
    "items": {
        "type": "OBJECT",
        "properties": {"id": {"type": "STRING"}, **{field: {"type": "STRING"} for field in FIELDS}},
        "required": ["id", *FIELDS],
    },
}


def main():
    data_dir, limit, dry_run = parse_args(sys.argv[1:])
    output_path = os.path.join(data_dir, "K-Video", "k_video_filming_location_translation.csv")
    saved = read_saved(output_path)
    pending = [p for p in read_csv(os.path.join(data_dir, "K-Video", "k_video_filming_location.csv"))
               if any((p["tmdb_id"], p["place_name"], lang) not in saved for lang in LANGUAGES)]
    if limit is not None:
        pending = pending[:limit]
    calls = (len(pending) + BATCH_SIZE - 1) // BATCH_SIZE
    model = os.environ.get("GEMINI_MODEL", DEFAULT_MODEL).strip()
    print(f"번역할 촬영지 {len(pending)}곳, 호출 {calls}번, 모델 {model}", file=sys.stderr)
    if dry_run or not pending:
        return
    api_key = os.environ.get("GEMINI_API_KEY", "").strip()
    if not api_key:
        print("환경변수 GEMINI_API_KEY 가 비어 있습니다.", file=sys.stderr)
        sys.exit(1)

    titles = read_titles(os.path.join(data_dir, "K-Video", "k_video_translation.csv"))
    written, rejected, usage = 0, [], {"prompt": 0, "output": 0}
    for start in range(0, len(pending), BATCH_SIZE):
        batch = pending[start:start + BATCH_SIZE]
        items = request_translations(batch, titles, api_key, model, usage)
        rows = to_rows(batch, items, saved, rejected)
        append_rows(output_path, rows)
        written += len(rows)
        print(f"  {min(start + BATCH_SIZE, len(pending))}/{len(pending)} 처리", file=sys.stderr)
        if start + BATCH_SIZE < len(pending):
            time.sleep(REQUEST_INTERVAL_SECONDS)
    print(f"저장 {written}행, 저장 안 함 {len(rejected)}건 {rejected[:10]}", file=sys.stderr)
    print(f"토큰: 입력 {usage['prompt']:,}, 출력(생각 포함) {usage['output']:,}", file=sys.stderr)


def parse_args(args):
    limit, dry_run = None, "--dry-run" in args
    args = [a for a in args if a != "--dry-run"]
    if "--limit" in args:
        index = args.index("--limit")
        limit = int(args[index + 1])
        args = args[:index] + args[index + 2:]
    if len(args) != 1:
        print(__doc__, file=sys.stderr)
        sys.exit(1)
    return args[0], limit, dry_run


def read_csv(path):
    with open(path, encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


# 작품 제목 공식 번역: {tmdb_id: {language: title}}
def read_titles(path):
    titles = {}
    for row in read_csv(path):
        if row["title"].strip():
            titles.setdefault(row["tmdb_id"], {})[row["language"]] = row["title"].strip()
    return titles


def read_saved(path):
    if not os.path.exists(path):
        return set()
    return {(row["tmdb_id"], row["place_name"], row["language"]) for row in read_csv(path)}


def item_id(place):
    return place["tmdb_id"] + ":" + place["place_name"]


# 한 묶음을 Gemini 에 보내 번역 목록을 받는다. 작품 제목 번역을 같이 넘겨 표기를 맞춘다
def request_translations(batch, titles, api_key, model, usage):
    items = [{"id": item_id(p), "title": {"ko": p["video_title"], **titles.get(p["tmdb_id"], {})},
              "place": p["place_name"], "english_hint": p["place_name_en"],
              "region": build.REGIONS[p["region"]][0]["en"] if p["region"] in build.REGIONS else "",
              "scene": p["scene"]} for p in batch]
    payload = {
        "systemInstruction": {"parts": [{"text": INSTRUCTIONS}]},
        "contents": [{"role": "user", "parts": [{"text": json.dumps(items, ensure_ascii=False)}]}],
        "generationConfig": {"responseMimeType": "application/json", "responseSchema": RESPONSE_SCHEMA,
                             "thinkingConfig": {"thinkingLevel": "low"}},
    }
    request = urllib.request.Request(
        API_URL.format(model=model),
        data=json.dumps(payload).encode("utf-8"),
        headers={"x-goog-api-key": api_key, "Content-Type": "application/json"},
    )
    for attempt in range(1, MAX_ATTEMPTS + 1):
        try:
            with urllib.request.urlopen(request, timeout=300) as response:
                body = json.load(response)
            meta = body.get("usageMetadata", {})
            usage["prompt"] += meta.get("promptTokenCount", 0)
            usage["output"] += meta.get("candidatesTokenCount", 0) + meta.get("thoughtsTokenCount", 0)
            parts = body["candidates"][0]["content"]["parts"]
            return json.loads("".join(p.get("text", "") for p in parts if not p.get("thought")))
        except urllib.error.HTTPError as e:
            detail = e.read().decode("utf-8", "replace")
            if e.code in (400, 401, 403, 404) or (e.code == 429 and "PerDay" in detail):
                print(f"Gemini 요청 오류 ({e.code}): {detail[:300]}", file=sys.stderr)
                sys.exit(1)
            time.sleep(15 * attempt)
        except (urllib.error.URLError, TimeoutError, ValueError, KeyError):
            time.sleep(10 * attempt)
    return []


# 번역을 CSV 행으로 바꾼다. 이미 저장된 언어는 건너뛰고, 한글이 남았거나 빈 번역은 저장하지 않는다.
# 장면 설명이 없는 곳은 이름만 번역한다
def to_rows(batch, items, saved, rejected):
    by_id = {str(item.get("id")): item for item in items}
    rows = []
    for place in batch:
        item = by_id.get(item_id(place))
        if item is None:
            rejected.append(item_id(place) + " 응답 없음")
            continue
        for language in LANGUAGES:
            if (place["tmdb_id"], place["place_name"], language) in saved:
                continue
            name = (item.get("name_" + language) or "").strip()
            scene = (item.get("scene_" + language) or "").strip() if place["scene"] else ""
            if not name or HANGUL.search(name + scene) or (place["scene"] and not scene):
                rejected.append(f"{item_id(place)} {language}")
                continue
            region = build.REGIONS[place["region"]][0][language] if place["region"] in build.REGIONS else ""
            rows.append([place["tmdb_id"], place["place_name"], language, name, region, scene, "machine"])
    return rows


def append_rows(path, rows):
    exists = os.path.exists(path)
    with open(path, "a", encoding="utf-8-sig" if not exists else "utf-8", newline="") as f:
        writer = csv.writer(f)
        if not exists:
            writer.writerow(OUTPUT_HEADER)
        writer.writerows(rows)


if __name__ == "__main__":
    main()
