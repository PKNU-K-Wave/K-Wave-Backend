"""아티스트 소개·팬덤명·팬덤 문화(한국어)를 Gemini API 로 en/zh/ja 번역해 번역 CSV 로 저장한다.

사용법:
    python scripts/translate_artists.py <K-Wave-Data 폴더> [--limit N]
예시:
    python scripts/translate_artists.py ../K-Wave-Data --limit 3

읽는 파일: K-Pop/k_music_artist.csv (소개가 있는 아티스트만)
만드는 파일: K-Pop/k_artist_translation.csv (artist_id, language, description, fandom_name, fandom_culture, source)

준비: Google AI Studio 에서 받은 키를 환경변수 GEMINI_API_KEY 에 넣는다. 키를 코드나 git 에 넣지 않는다.
      모델은 GEMINI_MODEL(기본 gemini-3-flash-preview), 한 요청에 묶는 아티스트 수는 GEMINI_BATCH_SIZE(기본 10)로 바꿀 수 있다.
동작:
    - 출력 CSV 에 이미 있는 언어는 다시 저장하지 않는다. 중간에 멈춰도 다시 실행하면 빠진 것만 이어서 한다.
    - 요청 사이에 간격을 둬 무료 등급 속도 제한을 지키고, 하루 한도를 다 쓰면 지금까지 결과를 저장하고 멈춘다.
    - 팬덤명이 이미 로마자면 그대로 쓰고, 한글이면 공식 표기로 번역한다. 공식 팬덤명이 없다는 표시(현재준비중)는 비워 둔다.
    - 번역문에 한글이 한 글자라도 남으면 번역이 덜 된 것으로 보고 저장하지 않는다 (다음 실행 때 다시 번역).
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
BATCH_SIZE = int(os.environ.get("GEMINI_BATCH_SIZE", "10"))
REQUEST_INTERVAL_SECONDS = 7
MAX_ATTEMPTS = 5
OUTPUT_HEADER = ["artist_id", "language", "description", "fandom_name", "fandom_culture", "source"]
HANGUL = re.compile("[가-힣]")
# 데이터에서 공식 팬덤명이 아직 없다는 뜻으로 쓰는 값
NO_FANDOM_NAME = "현재준비중"

INSTRUCTIONS = """You translate Korean introductions of K-pop artists and of their fan communities (fandoms)
for foreign fans on a K-culture curation site. Translate each item's Korean texts into
English (en), Simplified Chinese (zh) and Japanese (ja).

Input fields: "name_en" is the artist's official English name, "description" is the artist introduction,
"fandom_culture" describes the fandom, and "fandom_name" (only present when it is written in Korean)
is the fandom's name.

Rules:
- Translate faithfully. Do not add, drop, summarize or reorder content.
- Write the artist with its official English name (name_en) in en. In zh and ja use the official local name
  if one is well known (e.g. 防弹少年团, 東方神起), otherwise the official English name.
- Members, songs, albums, agencies and programs: use the official name well known in that language;
  otherwise keep the official English title or romanized Korean. Never invent new song titles.
- Fandom names and slogans: use the official spelling (e.g. 아미 -> ARMY). If a fandom name has no official
  romanization, romanize it.
- Korean fandom terms with no direct equivalent: write the term in romanized Korean followed by a short
  explanation in parentheses the first time it appears.
- Use natural, plain explanatory prose. Keep paragraph breaks.
- zh must be Simplified Chinese. Do not leave Korean (Hangul) text in the output.

Return a JSON array with one object per input item:
{"id": <same id>, "en": {...}, "zh": {...}, "ja": {...}} where each language object has
"description", "fandom_culture" and, only when the input has fandom_name, "fandom_name"."""

LANGUAGE_SCHEMA = {
    "type": "OBJECT",
    "properties": {
        "description": {"type": "STRING"},
        "fandom_name": {"type": "STRING"},
        "fandom_culture": {"type": "STRING"},
    },
    "required": ["description", "fandom_culture"],
}
RESPONSE_SCHEMA = {
    "type": "ARRAY",
    "items": {
        "type": "OBJECT",
        "properties": {"id": {"type": "STRING"}, **{language: LANGUAGE_SCHEMA for language in LANGUAGES}},
        "required": ["id", *LANGUAGES],
    },
}


class DailyQuotaExceeded(Exception):
    pass


def main():
    data_dir, limit = parse_args(sys.argv[1:])
    api_key = os.environ.get("GEMINI_API_KEY", "").strip()
    if not api_key:
        print("환경변수 GEMINI_API_KEY 가 비어 있습니다.", file=sys.stderr)
        sys.exit(1)
    model = os.environ.get("GEMINI_MODEL", DEFAULT_MODEL).strip()
    source_path = os.path.join(data_dir, "K-Pop", "k_music_artist.csv")
    output_path = os.path.join(data_dir, "K-Pop", "k_artist_translation.csv")

    saved = read_saved_languages(output_path)
    pending = [artist for artist in read_artists(source_path) if saved.get(artist["id"], set()) < set(LANGUAGES)]
    if limit is not None:
        pending = pending[:limit]
    print(f"번역할 아티스트 {len(pending)}명, 모델 {model}, 한 요청에 {BATCH_SIZE}명", file=sys.stderr)

    stats = translate_all(pending, output_path, api_key, model, saved)
    print_summary(stats)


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


# 아티스트 CSV 에서 소개가 있는 아티스트를 읽는다
def read_artists(path):
    with open(path, encoding="utf-8-sig", newline="") as f:
        artists = []
        for row in csv.DictReader(f):
            description = row["description"].strip()
            if not description:
                continue
            fandom_name = row["fandom_name"].strip()
            artists.append({
                "id": row["artist_id"].strip(),
                "name_en": row["artist_name_en"].strip() or row["artist_name"].strip(),
                "description": description,
                "fandom_name": "" if fandom_name == NO_FANDOM_NAME else fandom_name,
                "fandom_culture": row["fandom_culture"].strip(),
            })
        return artists


# 출력 CSV 에 아티스트별로 이미 저장된 언어를 모은다. 파일이 없으면 비어 있다
def read_saved_languages(path):
    if not os.path.exists(path):
        return {}
    saved = {}
    with open(path, encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            saved.setdefault(row["artist_id"], set()).add(row["language"])
    return saved


# 묶음 단위로 번역해 바로바로 출력 CSV 에 덧붙인다
def translate_all(pending, output_path, api_key, model, saved):
    stats = {"artists": 0, "rows": 0, "rejected": [], "failed": [], "tokens_in": 0, "tokens_out": 0}
    for start in range(0, len(pending), BATCH_SIZE):
        batch = pending[start:start + BATCH_SIZE]
        try:
            items, usage = request_translations(batch, api_key, model)
        except DailyQuotaExceeded:
            print("오늘 무료 한도를 다 썼습니다. 지금까지 결과는 저장했고, 내일 다시 실행하면 이어서 합니다.", file=sys.stderr)
            break
        stats["tokens_in"] += usage.get("promptTokenCount", 0)
        stats["tokens_out"] += usage.get("candidatesTokenCount", 0) + usage.get("thoughtsTokenCount", 0)
        append_rows(output_path, to_rows(batch, items, stats, saved))
        print(f"  {min(start + BATCH_SIZE, len(pending))}/{len(pending)} 처리", file=sys.stderr)
        time.sleep(REQUEST_INTERVAL_SECONDS)
    return stats


# 한 묶음을 Gemini 에 보내 번역 목록과 사용량을 받는다. 로마자 팬덤명은 번역할 필요가 없어 보내지 않는다
def request_translations(batch, api_key, model):
    inputs = []
    for artist in batch:
        item = {key: artist[key] for key in ("id", "name_en", "description", "fandom_culture")}
        if HANGUL.search(artist["fandom_name"]):
            item["fandom_name"] = artist["fandom_name"]
        inputs.append(item)
    payload = {
        "systemInstruction": {"parts": [{"text": INSTRUCTIONS}]},
        "contents": [{"role": "user", "parts": [{"text": json.dumps(inputs, ensure_ascii=False)}]}],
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
            return parse_items(body), body.get("usageMetadata", {})
        except urllib.error.HTTPError as e:
            wait_or_stop(e, attempt)
        except (urllib.error.URLError, TimeoutError, ValueError, KeyError):
            time.sleep(10 * attempt)
    return [], {}


# 오류 종류에 따라 기다렸다 다시 하거나, 하루 한도 초과·키 오류면 멈춘다
def wait_or_stop(error, attempt):
    detail = error.read().decode("utf-8", "replace")
    if error.code in (400, 401, 402, 403, 404):
        print(f"Gemini 요청 오류 ({error.code}): {detail[:300]}", file=sys.stderr)
        sys.exit(1)
    if error.code == 429 and "PerDay" in detail:
        raise DailyQuotaExceeded()
    retry = re.search(r'"retryDelay":\s*"(\d+)', detail)
    time.sleep(int(retry.group(1)) + 1 if retry else 15 * attempt)


# 응답 본문에서 JSON 배열을 꺼낸다
def parse_items(body):
    parts = body["candidates"][0]["content"]["parts"]
    text = "".join(part.get("text", "") for part in parts if not part.get("thought"))
    return json.loads(text)


# 번역 목록을 CSV 행으로 바꾼다. 이미 저장된 언어는 건너뛰고, 빠진 아티스트와 덜 된 번역은 통계에 남긴다
def to_rows(batch, items, stats, saved):
    by_id = {str(item.get("id")): item for item in items}
    rows = []
    for artist in batch:
        item = by_id.get(artist["id"])
        if item is None:
            stats["failed"].append(artist["id"])
            continue
        stats["artists"] += 1
        for language in LANGUAGES:
            if language in saved.get(artist["id"], set()):
                continue
            translated = item.get(language) or {}
            description = (translated.get("description") or "").strip()
            fandom_culture = (translated.get("fandom_culture") or "").strip()
            fandom_name = artist["fandom_name"]
            if HANGUL.search(fandom_name):
                fandom_name = (translated.get("fandom_name") or "").strip()
            texts = (description, fandom_culture, fandom_name)
            if not description or not fandom_culture or any(HANGUL.search(text) for text in texts):
                stats["rejected"].append(f"{artist['id']}:{language}")
                continue
            rows.append([artist["id"], language, description, fandom_name, fandom_culture, "machine"])
            saved.setdefault(artist["id"], set()).add(language)
    stats["rows"] += len(rows)
    return rows


# 출력 CSV 에 행을 덧붙인다. 파일이 없으면 머리글부터 쓴다
def append_rows(path, rows):
    is_new = not os.path.exists(path)
    with open(path, "a", encoding="utf-8-sig" if is_new else "utf-8", newline="") as f:
        writer = csv.writer(f)
        if is_new:
            writer.writerow(OUTPUT_HEADER)
        writer.writerows(rows)


def print_summary(stats):
    print(f"번역 완료 아티스트 {stats['artists']}명, 저장한 행 {stats['rows']}개", file=sys.stderr)
    print(f"사용 토큰: 입력 {stats['tokens_in']:,} / 출력(생각 포함) {stats['tokens_out']:,}", file=sys.stderr)
    if stats["failed"]:
        print(f"응답에서 빠진 아티스트 {len(stats['failed'])}명 (다시 실행하면 재시도): {', '.join(stats['failed'][:20])}",
              file=sys.stderr)
    if stats["rejected"]:
        print(f"번역이 안 된 언어 {len(stats['rejected'])}건: {', '.join(stats['rejected'][:20])}", file=sys.stderr)


if __name__ == "__main__":
    main()
