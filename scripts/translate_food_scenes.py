"""작품 속 음식 장면 설명(한국어)을 Gemini API 로 en/zh/ja 번역해 번역 CSV 로 저장한다.

사용법:
    python scripts/translate_food_scenes.py <K-Wave-Data 경로> [--limit N]
예시:
    python scripts/translate_food_scenes.py ../K-Wave-Data
입력:
    K-Video/k_video_food.csv          (tmdb_id, video_title, food_id, food_name, scene, source_url)
    K-Video/k_video_translation.csv   작품 제목 공식 번역 (번역 문맥과 제목 표기 통일용)
    K-Food/k_food_translation.csv     음식 이름 en/ja/zh (앱에 나가는 이름과 표기 통일용)
출력:
    K-Video/k_video_food_translation.csv  (tmdb_id, food_id, language, scene, source=machine)

준비: 환경변수 GEMINI_API_KEY 에 키를 넣는다. 키를 코드나 git 에 넣지 않는다.
      모델은 GEMINI_MODEL(기본 gemini-3-flash-preview).
동작:
    - 출력 CSV 에 이미 있는 (작품, 음식, 언어)는 다시 저장하지 않는다. 다시 실행하면 빠진 것만 이어서 한다.
    - 번역문에 한글이 한 글자라도 남으면 덜 된 번역으로 보고 저장하지 않는다.
파이썬 표준 라이브러리만 쓴다.
"""

import csv
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request

API_URL = "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
DEFAULT_MODEL = "gemini-3-flash-preview"
LANGUAGES = ("en", "zh", "ja")
BATCH_SIZE = 30
REQUEST_INTERVAL_SECONDS = 7
MAX_ATTEMPTS = 5
OUTPUT_HEADER = ["tmdb_id", "food_id", "language", "scene", "source"]
HANGUL = re.compile("[가-힣]")

INSTRUCTIONS = """You translate short Korean descriptions of the scene in which a Korean food appears in a Korean film
or TV drama, for foreign viewers of a K-culture site. Translate each item's Korean "scene" into English (en),
Simplified Chinese (zh) and Japanese (ja).

Rules:
- Translate faithfully as one short phrase or sentence. Do not add, drop or explain content.
- Food names: use the food name given for that language in "food" (e.g. food.en for en). If it has an
  explanation in parentheses, you may drop the parentheses to keep the sentence short.
- Other dishes or products named in the scene (e.g. a shop's menu item): translate or romanize them by meaning;
  do not reuse an unrelated food name.
- Titles of works: use the title given for that language in "title" when present.
- Character and people's names: use the official localized name if one is well known in that language;
  otherwise romanize the Korean name (Revised Romanization, e.g. Seo Dal-mi) in every language.
- Quoted lines and shop names in quotes: translate the meaning and keep the quotes.
- zh must be Simplified Chinese. Never leave Korean (Hangul) text in any field.

Return a JSON array with one object per input item: {"id": <same id>, "en": "...", "zh": "...", "ja": "..."}."""

RESPONSE_SCHEMA = {
    "type": "ARRAY",
    "items": {
        "type": "OBJECT",
        "properties": {"id": {"type": "STRING"}, "en": {"type": "STRING"}, "zh": {"type": "STRING"}, "ja": {"type": "STRING"}},
        "required": ["id", "en", "zh", "ja"],
    },
}


def main():
    data_dir, limit = parse_args(sys.argv[1:])
    api_key = os.environ.get("GEMINI_API_KEY", "").strip()
    if not api_key:
        print("환경변수 GEMINI_API_KEY 가 비어 있습니다.", file=sys.stderr)
        sys.exit(1)
    model = os.environ.get("GEMINI_MODEL", DEFAULT_MODEL).strip()
    output_path = os.path.join(data_dir, "K-Video", "k_video_food_translation.csv")

    titles = read_titles(os.path.join(data_dir, "K-Video", "k_video_translation.csv"))
    foods = read_food_names(os.path.join(data_dir, "K-Food", "k_food_translation.csv"))
    saved = read_saved(output_path)
    pending = [s for s in read_scenes(os.path.join(data_dir, "K-Video", "k_video_food.csv"))
               if any((s["tmdb_id"], s["food_id"], lang) not in saved for lang in LANGUAGES)]
    if limit is not None:
        pending = pending[:limit]
    print(f"번역할 장면 {len(pending)}개, 모델 {model}", file=sys.stderr)

    written, rejected = 0, []
    for start in range(0, len(pending), BATCH_SIZE):
        batch = pending[start:start + BATCH_SIZE]
        items = request_translations(batch, titles, foods, api_key, model)
        rows = to_rows(batch, items, saved, rejected)
        append_rows(output_path, rows)
        written += len(rows)
        print(f"  {min(start + BATCH_SIZE, len(pending))}/{len(pending)} 처리", file=sys.stderr)
        if start + BATCH_SIZE < len(pending):
            time.sleep(REQUEST_INTERVAL_SECONDS)
    print(f"저장 {written}행, 저장 안 함 {len(rejected)}건 {rejected[:10]}", file=sys.stderr)


def parse_args(args):
    limit = None
    if "--limit" in args:
        index = args.index("--limit")
        limit = int(args[index + 1])
        args = args[:index] + args[index + 2:]
    if len(args) != 1:
        print(__doc__, file=sys.stderr)
        sys.exit(1)
    return args[0], limit


def read_csv(path):
    with open(path, encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


def read_scenes(path):
    return [row for row in read_csv(path) if row["tmdb_id"].strip() and row["scene"].strip()]


# 작품 제목 공식 번역: {tmdb_id: {language: title}}
def read_titles(path):
    titles = {}
    for row in read_csv(path):
        if row["title"].strip():
            titles.setdefault(row["tmdb_id"], {})[row["language"]] = row["title"].strip()
    return titles


# 음식 이름: 앱이 실제로 보여 주는 번역 이름 {food_id: {ko, en, ja, zh}}
# k_food.csv 의 name_ja·name_zh 는 위키데이터 원본 표기라 어색한 것이 섞여 있어 쓰지 않는다
def read_food_names(path):
    names = {}
    for row in read_csv(path):
        if row["name"].strip():
            names.setdefault(row["food_id"], {})[row["language"]] = row["name"].strip()
    return names


def read_saved(path):
    if not os.path.exists(path):
        return set()
    return {(row["tmdb_id"], row["food_id"], row["language"]) for row in read_csv(path)}


def item_id(scene):
    return scene["tmdb_id"] + ":" + scene["food_id"]


# 한 묶음을 Gemini 에 보내 번역 목록을 받는다. 제목·음식 이름을 같이 넘겨 표기를 맞춘다
def request_translations(batch, titles, foods, api_key, model):
    items = [{"id": item_id(s), "title": {"ko": s["video_title"], **titles.get(s["tmdb_id"], {})},
              "food": foods.get(s["food_id"], {"ko": s["food_name"]}), "scene": s["scene"]} for s in batch]
    payload = {
        "systemInstruction": {"parts": [{"text": INSTRUCTIONS}]},
        "contents": [{"role": "user", "parts": [{"text": json.dumps(items, ensure_ascii=False)}]}],
        "generationConfig": {"responseMimeType": "application/json", "responseSchema": RESPONSE_SCHEMA},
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


# 번역을 CSV 행으로 바꾼다. 이미 저장된 언어는 건너뛰고, 한글이 남은 번역은 저장하지 않는다
def to_rows(batch, items, saved, rejected):
    by_id = {str(item.get("id")): item for item in items}
    rows = []
    for scene in batch:
        item = by_id.get(item_id(scene))
        if item is None:
            rejected.append(item_id(scene) + " 응답 없음")
            continue
        for language in LANGUAGES:
            if (scene["tmdb_id"], scene["food_id"], language) in saved:
                continue
            text = (item.get(language) or "").strip()
            if not text or HANGUL.search(text):
                rejected.append(f"{item_id(scene)} {language}")
                continue
            rows.append([scene["tmdb_id"], scene["food_id"], language, text, "machine"])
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
