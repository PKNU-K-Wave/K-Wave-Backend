"""대표 음식의 이름·소개·주재료·맛·먹는 법을 Gemini API 로 ko/en/zh/ja 로 써서 번역 CSV 로 저장한다.

사용법:
    python scripts/write_food_texts.py <K-Wave-Data 폴더> [--limit N]
예시:
    python scripts/write_food_texts.py ../K-Wave-Data --limit 3

읽는 파일: K-Food/k_food.csv (scripts/collect_food_data.py 가 만든 대표 음식)
만드는 파일: K-Food/k_food_translation.csv (food_id, language, name, description, ingredients, taste, how_to_eat, source)

준비: Google AI Studio 에서 받은 키를 환경변수 GEMINI_API_KEY 에 넣는다. 키를 코드나 git 에 넣지 않는다.
      모델은 GEMINI_MODEL(기본 gemini-3-flash-preview), 한 요청에 묶는 음식 수는 GEMINI_BATCH_SIZE(기본 10)로 바꿀 수 있다.
동작:
    - 음식에는 한국어 소개 원문이 없어서 번역이 아니라 네 언어를 함께 쓴다. 한국어(ko)도 이 CSV 에 들어간다.
    - Wikidata 영·일·중 이름(k_food.csv name_en 등)과 로마자 표기를 이름 참고값으로 넘긴다.
    - 출력 CSV 에 이미 있는 언어는 다시 저장하지 않는다. 중간에 멈춰도 다시 실행하면 빠진 것만 이어서 한다.
    - 요청 사이에 간격을 둬 무료 등급 속도 제한을 지키고, 하루 한도를 다 쓰면 지금까지 결과를 저장하고 멈춘다.
    - en/zh/ja 에 한글이 한 글자라도 남거나 ko 에 한글이 없으면 덜 된 것으로 보고 저장하지 않는다 (다음 실행 때 다시).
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
LANGUAGES = ("ko", "en", "zh", "ja")
BATCH_SIZE = int(os.environ.get("GEMINI_BATCH_SIZE", "10"))
REQUEST_INTERVAL_SECONDS = 7
MAX_ATTEMPTS = 5
FIELDS = ("name", "description", "ingredients", "taste", "how_to_eat")
OUTPUT_HEADER = ["food_id", "language", *FIELDS, "source"]
HANGUL = re.compile("[가-힣]")
CATEGORY_NAMES = {"RICE": "rice / porridge", "NOODLE": "noodles / dumplings", "SOUP": "soup", "STEW": "stew / hot pot",
                  "GRILL": "grilled, stir-fried or braised dish", "SIDE": "side dish / kimchi", "STREET": "street food",
                  "RICE_CAKE": "rice cake (tteok)", "DESSERT": "traditional dessert / snack", "DRINK": "drink"}

INSTRUCTIONS = """You write short guide texts about Korean dishes for foreign visitors on a K-culture curation site.
For each dish, write the texts in Korean (ko), English (en), Simplified Chinese (zh) and Japanese (ja).

Input fields: "name" is the Korean dish name, "romanized" its romanization, "category" the dish type,
"name_hints" are names from Wikidata (may be missing or imprecise), "spice_level" is 0 (not spicy) to 3 (very spicy).

For every language write:
- "name": the dish name commonly used in that language. en: the established romanized name, adding a short
  English gloss in parentheses only when the romanized name alone is unclear (e.g. "Kimchi-jjigae (Kimchi Stew)").
  zh/ja: the established local name if there is one, otherwise a transliteration. ko: the Korean name as given.
- "description": 2-3 sentences on what the dish is and when Koreans usually eat it.
- "ingredients": one sentence listing the main ingredients of the common version.
- "taste": one sentence on taste and texture, consistent with spice_level.
- "how_to_eat": one sentence with a practical tip on how it is served or eaten.

Rules:
- Only state widely known, general facts. Do not invent history, dates, statistics, places or brand names.
- Describe the common, standard version of the dish, not regional variations.
- The four languages must say the same thing. Use plain, friendly prose without marketing language.
- zh must be Simplified Chinese. Do not leave Korean (Hangul) text in en, zh or ja.

Return a JSON array with one object per input item:
{"id": <same id>, "ko": {...}, "en": {...}, "zh": {...}, "ja": {...}} where each language object has
"name", "description", "ingredients", "taste" and "how_to_eat"."""

LANGUAGE_SCHEMA = {
    "type": "OBJECT",
    "properties": {field: {"type": "STRING"} for field in FIELDS},
    "required": list(FIELDS),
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
    source_path = os.path.join(data_dir, "K-Food", "k_food.csv")
    output_path = os.path.join(data_dir, "K-Food", "k_food_translation.csv")

    saved = read_saved_languages(output_path)
    pending = [food for food in read_foods(source_path) if saved.get(food["id"], set()) < set(LANGUAGES)]
    if limit is not None:
        pending = pending[:limit]
    print(f"글을 쓸 음식 {len(pending)}개, 모델 {model}, 한 요청에 {BATCH_SIZE}개", file=sys.stderr)

    stats = write_all(pending, output_path, api_key, model, saved)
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


def read_foods(path):
    with open(path, encoding="utf-8-sig", newline="") as f:
        foods = []
        for row in csv.DictReader(f):
            hints = {lang: row[f"name_{lang}"].strip() for lang in ("en", "zh", "ja") if row[f"name_{lang}"].strip()}
            foods.append({
                "id": row["food_id"].strip(), "name": row["name"].strip(), "romanized": row["name_romanized"].strip(),
                "category": CATEGORY_NAMES.get(row["category_code"].strip(), row["category_code"].strip()),
                "name_hints": hints, "spice_level": int(row["spice_level"] or 0),
            })
        return foods


# 출력 CSV 에 음식별로 이미 저장된 언어를 모은다. 파일이 없으면 비어 있다
def read_saved_languages(path):
    if not os.path.exists(path):
        return {}
    saved = {}
    with open(path, encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            saved.setdefault(row["food_id"], set()).add(row["language"])
    return saved


# 묶음 단위로 요청해 바로바로 출력 CSV 에 덧붙인다
def write_all(pending, output_path, api_key, model, saved):
    stats = {"foods": 0, "rows": 0, "rejected": [], "failed": [], "tokens_in": 0, "tokens_out": 0}
    for start in range(0, len(pending), BATCH_SIZE):
        batch = pending[start:start + BATCH_SIZE]
        try:
            items, usage = request_texts(batch, api_key, model)
        except DailyQuotaExceeded:
            print("오늘 무료 한도를 다 썼습니다. 지금까지 결과는 저장했고, 내일 다시 실행하면 이어서 합니다.", file=sys.stderr)
            break
        stats["tokens_in"] += usage.get("promptTokenCount", 0)
        stats["tokens_out"] += usage.get("candidatesTokenCount", 0) + usage.get("thoughtsTokenCount", 0)
        append_rows(output_path, to_rows(batch, items, stats, saved))
        print(f"  {min(start + BATCH_SIZE, len(pending))}/{len(pending)} 처리", file=sys.stderr, flush=True)
        time.sleep(REQUEST_INTERVAL_SECONDS)
    return stats


def request_texts(batch, api_key, model):
    payload = {
        "systemInstruction": {"parts": [{"text": INSTRUCTIONS}]},
        "contents": [{"role": "user", "parts": [{"text": json.dumps(batch, ensure_ascii=False)}]}],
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


def parse_items(body):
    parts = body["candidates"][0]["content"]["parts"]
    text = "".join(part.get("text", "") for part in parts if not part.get("thought"))
    return json.loads(text)


# 응답을 CSV 행으로 바꾼다. 이미 저장된 언어는 건너뛰고, 빠진 음식과 덜 된 글은 통계에 남긴다
def to_rows(batch, items, stats, saved):
    by_id = {str(item.get("id")): item for item in items}
    rows = []
    for food in batch:
        item = by_id.get(food["id"])
        if item is None:
            stats["failed"].append(food["id"])
            continue
        stats["foods"] += 1
        for language in LANGUAGES:
            if language in saved.get(food["id"], set()):
                continue
            texts = [((item.get(language) or {}).get(field) or "").strip() for field in FIELDS]
            if language == "ko":
                texts[0] = food["name"]
            incomplete = not all(texts) or (language == "ko") != bool(HANGUL.search(" ".join(texts[1:])))
            if incomplete or (language != "ko" and any(HANGUL.search(t) for t in texts)):
                stats["rejected"].append(f"{food['id']}:{language}")
                continue
            rows.append([food["id"], language, *texts, "machine"])
            saved.setdefault(food["id"], set()).add(language)
    stats["rows"] += len(rows)
    return rows


def append_rows(path, rows):
    is_new = not os.path.exists(path)
    with open(path, "a", encoding="utf-8-sig" if is_new else "utf-8", newline="") as f:
        writer = csv.writer(f)
        if is_new:
            writer.writerow(OUTPUT_HEADER)
        writer.writerows(rows)


def print_summary(stats):
    print(f"글을 쓴 음식 {stats['foods']}개, 저장한 행 {stats['rows']}개", file=sys.stderr)
    print(f"사용 토큰: 입력 {stats['tokens_in']:,} / 출력(생각 포함) {stats['tokens_out']:,}", file=sys.stderr)
    if stats["failed"]:
        print(f"응답에서 빠진 음식 {len(stats['failed'])}개 (다시 실행하면 재시도): {', '.join(stats['failed'][:20])}",
              file=sys.stderr)
    if stats["rejected"]:
        print(f"덜 된 언어 {len(stats['rejected'])}건: {', '.join(stats['rejected'][:20])}", file=sys.stderr)


if __name__ == "__main__":
    main()
