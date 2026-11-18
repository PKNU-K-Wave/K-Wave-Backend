"""유행 아이템(한국어 이름·설명·예문)을 Gemini API 로 en/ja/zh 번역해 번역 CSV 로 저장한다.

사용법:
    python scripts/translate_trend_items.py <k_trend_item.csv> <출력 CSV>
예시:
    python scripts/translate_trend_items.py ../K-Wave-Data/K-Trend/k_trend_item.csv ../K-Wave-Data/K-Trend/k_trend_item_translation.csv

준비: 환경변수 GEMINI_API_KEY (모델은 GEMINI_MODEL, 기본 gemini-3-flash-preview).
동작:
    - 이름·설명은 번역하고, 예문은 한국어 그대로 두고 뜻(example_meaning)만 번역한다 (한국어 학습용).
    - 출력 CSV 에 이미 있는 (아이템, 언어)는 다시 번역하지 않는다. 고친 번역을 지키려면 그 행을 그대로 두면 된다.
      다시 번역하고 싶은 아이템은 출력 CSV 에서 그 행을 지운 뒤 실행한다.
    - 번역문에 한글이 남으면 덜 된 번역으로 보고 저장하지 않는다.
    - 결과는 기계 번역이라 적재 전에 사람이 검수한다.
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
LANGUAGES = ("en", "ja", "zh")
BATCH_SIZE = 20
MAX_ATTEMPTS = 5
OUTPUT_HEADER = ["item_id", "language", "name", "description", "example_meaning"]
HANGUL = re.compile("[가-힣]")

INSTRUCTIONS = """You localize short entries about current Korean trends (foods, items, people, memes, places)
for foreign users of a K-culture app who want to chat with Koreans about what is popular now.
For each item translate into English (en), Japanese (ja) and Simplified Chinese (zh):
- name: the trend's name. Use the official or widely used localized name if one exists (e.g. a K-pop group's
  official romanized name). Otherwise romanize the Korean and add a 2-5 word gloss in parentheses,
  e.g. "Dujjonku (Dubai chewy cookie)". Do not leave Hangul.
- description: translate faithfully and naturally. Keep facts, numbers and dates. Do not add information.
- example_meaning: the meaning of the Korean example sentence, as natural casual speech.
zh must be Simplified Chinese. Never leave Korean (Hangul) text in any field.

Return a JSON array: {"id": <same id>, "en": {...}, "ja": {...}, "zh": {...}} where each language object has
"name", "description", "example_meaning"."""

LANGUAGE_OBJECT = {
    "type": "OBJECT",
    "properties": {
        "name": {"type": "STRING"},
        "description": {"type": "STRING"},
        "example_meaning": {"type": "STRING"},
    },
    "required": ["name", "description", "example_meaning"],
}
RESPONSE_SCHEMA = {
    "type": "ARRAY",
    "items": {
        "type": "OBJECT",
        "properties": {"id": {"type": "STRING"}, "en": LANGUAGE_OBJECT, "ja": LANGUAGE_OBJECT, "zh": LANGUAGE_OBJECT},
        "required": ["id", "en", "ja", "zh"],
    },
}


def main():
    if len(sys.argv) != 3:
        print(__doc__, file=sys.stderr)
        sys.exit(1)
    source_path, output_path = sys.argv[1], sys.argv[2]
    api_key = os.environ.get("GEMINI_API_KEY", "").strip()
    if not api_key:
        print("환경변수 GEMINI_API_KEY 가 비어 있습니다.", file=sys.stderr)
        sys.exit(1)
    model = os.environ.get("GEMINI_MODEL", DEFAULT_MODEL).strip()

    saved = read_saved(output_path)
    pending = [item for item in read_items(source_path) if saved.get(item["id"], set()) < set(LANGUAGES)]
    print(f"번역할 아이템 {len(pending)}개, 모델 {model}", file=sys.stderr)

    written, rejected = 0, []
    for start in range(0, len(pending), BATCH_SIZE):
        batch = pending[start:start + BATCH_SIZE]
        rows, bad = to_rows(batch, request(batch, api_key, model), saved)
        append_rows(output_path, rows)
        written += len(rows)
        rejected += bad
    print(f"저장한 행 {written}개", file=sys.stderr)
    if rejected:
        print(f"번역이 덜 돼 저장하지 않은 것 {len(rejected)}건 (다시 실행하면 재시도): {', '.join(rejected)}",
              file=sys.stderr)


def read_items(path):
    with open(path, encoding="utf-8-sig", newline="") as f:
        return [
            {"id": row["item_id"].strip(), "name": row["name"].strip(), "category": row["category"].strip(),
             "description": row["description"].strip(), "example": row["example"].strip()}
            for row in csv.DictReader(f)
            if row.get("item_id", "").strip() and row.get("name", "").strip()
        ]


def read_saved(path):
    if not os.path.exists(path):
        return {}
    saved = {}
    with open(path, encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            saved.setdefault(row["item_id"], set()).add(row["language"])
    return saved


def request(batch, api_key, model):
    payload = {
        "systemInstruction": {"parts": [{"text": INSTRUCTIONS}]},
        "contents": [{"role": "user", "parts": [{"text": json.dumps(batch, ensure_ascii=False)}]}],
        "generationConfig": {"responseMimeType": "application/json", "responseSchema": RESPONSE_SCHEMA},
    }
    req = urllib.request.Request(
        API_URL.format(model=model),
        data=json.dumps(payload).encode("utf-8"),
        headers={"x-goog-api-key": api_key, "Content-Type": "application/json"},
    )
    for attempt in range(1, MAX_ATTEMPTS + 1):
        try:
            with urllib.request.urlopen(req, timeout=300) as response:
                body = json.load(response)
            parts = body["candidates"][0]["content"]["parts"]
            return json.loads("".join(p.get("text", "") for p in parts if not p.get("thought")))
        except urllib.error.HTTPError as e:
            detail = e.read().decode("utf-8", "replace")
            if e.code in (400, 401, 403, 404):
                print(f"Gemini 요청 오류 ({e.code}): {detail[:300]}", file=sys.stderr)
                sys.exit(1)
            time.sleep(15 * attempt)
        except (urllib.error.URLError, TimeoutError, ValueError, KeyError):
            time.sleep(10 * attempt)
    return []


def to_rows(batch, items, saved):
    by_id = {str(item.get("id")): item for item in items}
    rows, rejected = [], []
    for source in batch:
        item = by_id.get(source["id"])
        for language in LANGUAGES:
            if language in saved.get(source["id"], set()):
                continue
            values = (item or {}).get(language) or {}
            fields = [(values.get(k) or "").strip() for k in ("name", "description", "example_meaning")]
            if not fields[0] or any(HANGUL.search(v) for v in fields):
                rejected.append(f"{source['id']}:{language}")
                continue
            rows.append([source["id"], language, *fields])
            saved.setdefault(source["id"], set()).add(language)
    return rows, rejected


def append_rows(path, rows):
    if not rows:
        return
    is_new = not os.path.exists(path)
    with open(path, "a", encoding="utf-8-sig" if is_new else "utf-8", newline="") as f:
        writer = csv.writer(f)
        if is_new:
            writer.writerow(OUTPUT_HEADER)
        writer.writerows(rows)


if __name__ == "__main__":
    main()
