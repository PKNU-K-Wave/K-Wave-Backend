"""문화 배경(한국어)을 Gemini API 로 en/zh/ja 번역해 번역 CSV 로 저장한다.

사용법:
    python scripts/translate_backgrounds.py <k_video_background.csv> <출력 CSV> [--limit N]
예시:
    python scripts/translate_backgrounds.py ../K-Wave-Data/K-Video/k_video_background.csv ../K-Wave-Data/K-Video/k_video_background_translation.csv --limit 20

준비: Google AI Studio 에서 받은 키를 환경변수 GEMINI_API_KEY 에 넣는다. 키를 코드나 git 에 넣지 않는다.
      모델은 GEMINI_MODEL(기본 gemini-3-flash-preview), 한 요청에 묶는 편수는 GEMINI_BATCH_SIZE(기본 30)로 바꿀 수 있다.
      무료 등급은 하루 요청 횟수가 적으므로 한 요청에 여러 편을 묶는다.
동작:
    - 출력 CSV 에 이미 있는 언어는 다시 저장하지 않는다. 중간에 멈춰도 다시 실행하면 빠진 것만 이어서 한다.
    - 요청 사이에 간격을 둬 무료 등급 속도 제한을 지킨다.
    - 하루 한도를 다 쓰면 지금까지 결과를 저장하고 멈춘다. 다음 날 다시 실행하면 된다.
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
BATCH_SIZE = int(os.environ.get("GEMINI_BATCH_SIZE", "30"))
REQUEST_INTERVAL_SECONDS = 7
MAX_ATTEMPTS = 5
OUTPUT_HEADER = ["tmdb_id", "language", "background_text", "source"]
HANGUL = re.compile("[가-힣]")

INSTRUCTIONS = """You translate Korean explanations of the Korean cultural background of films and TV dramas
for foreign viewers of a K-culture curation site. Translate each item's Korean text into
English (en), Simplified Chinese (zh) and Japanese (ja).

Rules:
- Translate faithfully. Do not add, drop, summarize or reorder content.
- Titles of works, people's names and group names: use the official localized name if one is well known
  in that language; otherwise keep the original as romanized Korean (en) or the commonly used form.
- Korean cultural terms with no direct equivalent: write the term in romanized Korean followed by a short
  explanation in parentheses the first time it appears, e.g. "banjiha (semi-basement home)".
  Ordinary words that have a normal equivalent (air-raid shelter, wedding, exam) are simply translated,
  never romanized. Do not repeat the same word inside its own parentheses.
- Use natural, plain explanatory prose. Keep paragraph breaks.
- zh must be Simplified Chinese. Do not leave Korean (Hangul) text in the output.

Return a JSON array with one object per input item: {"id": <same id>, "en": "...", "zh": "...", "ja": "..."}."""

RESPONSE_SCHEMA = {
    "type": "ARRAY",
    "items": {
        "type": "OBJECT",
        "properties": {
            "id": {"type": "STRING"},
            "en": {"type": "STRING"},
            "zh": {"type": "STRING"},
            "ja": {"type": "STRING"},
        },
        "required": ["id", "en", "zh", "ja"],
    },
}


class DailyQuotaExceeded(Exception):
    pass


def main():
    source_path, output_path, limit = parse_args(sys.argv[1:])
    api_key = os.environ.get("GEMINI_API_KEY", "").strip()
    if not api_key:
        print("환경변수 GEMINI_API_KEY 가 비어 있습니다.", file=sys.stderr)
        sys.exit(1)
    model = os.environ.get("GEMINI_MODEL", DEFAULT_MODEL).strip()

    saved = read_saved_languages(output_path)
    pending = [work for work in read_backgrounds(source_path) if saved.get(work[0], set()) < set(LANGUAGES)]
    if limit is not None:
        pending = pending[:limit]
    print(f"번역할 작품 {len(pending)}편, 모델 {model}, 한 요청에 {BATCH_SIZE}편", file=sys.stderr)

    stats = translate_all(pending, output_path, api_key, model, saved)
    print_summary(stats)


def parse_args(args):
    limit = None
    if "--limit" in args:
        index = args.index("--limit")
        limit = int(args[index + 1])
        args = args[:index] + args[index + 2:]
    if len(args) != 2:
        print(__doc__, file=sys.stderr)
        sys.exit(1)
    return args[0], args[1], limit


# 문화 배경 CSV 에서 (작품 ID, 한국어 설명) 목록을 읽는다. 설명이 빈 작품은 뺀다
def read_backgrounds(path):
    with open(path, encoding="utf-8-sig", newline="") as f:
        return [
            (row["작품_ID"].strip(), row["한국적_배경_설명"].strip())
            for row in csv.DictReader(f)
            if row["작품_ID"].strip().isdigit() and row["한국적_배경_설명"].strip()
        ]


# 출력 CSV 에 작품별로 이미 저장된 언어를 모은다. 파일이 없으면 비어 있다
def read_saved_languages(path):
    if not os.path.exists(path):
        return {}
    saved = {}
    with open(path, encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            saved.setdefault(row["tmdb_id"], set()).add(row["language"])
    return saved


# 묶음 단위로 번역해 바로바로 출력 CSV 에 덧붙인다
def translate_all(pending, output_path, api_key, model, saved):
    stats = {"works": 0, "rows": 0, "rejected": [], "failed": [], "tokens_in": 0, "tokens_out": 0, "stopped": False}
    for start in range(0, len(pending), BATCH_SIZE):
        batch = pending[start:start + BATCH_SIZE]
        try:
            items, usage = request_translations(batch, api_key, model)
        except DailyQuotaExceeded:
            print("오늘 무료 한도를 다 썼습니다. 지금까지 결과는 저장했고, 내일 다시 실행하면 이어서 합니다.", file=sys.stderr)
            stats["stopped"] = True
            break
        stats["tokens_in"] += usage.get("promptTokenCount", 0)
        stats["tokens_out"] += usage.get("candidatesTokenCount", 0) + usage.get("thoughtsTokenCount", 0)
        append_rows(output_path, to_rows(batch, items, stats, saved))
        print(f"  {min(start + BATCH_SIZE, len(pending))}/{len(pending)} 처리", file=sys.stderr)
        time.sleep(REQUEST_INTERVAL_SECONDS)
    return stats


# 한 묶음을 Gemini 에 보내 번역 목록과 사용량을 받는다
def request_translations(batch, api_key, model):
    payload = {
        "systemInstruction": {"parts": [{"text": INSTRUCTIONS}]},
        "contents": [{"role": "user", "parts": [{"text": json.dumps(
            [{"id": tmdb_id, "ko": text} for tmdb_id, text in batch], ensure_ascii=False)}]}],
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


# 번역 목록을 CSV 행으로 바꾼다. 이미 저장된 언어는 건너뛰고, 빠진 작품과 덜 된 번역은 통계에 남긴다
def to_rows(batch, items, stats, saved):
    by_id = {str(item.get("id")): item for item in items}
    rows = []
    for tmdb_id, _ in batch:
        item = by_id.get(tmdb_id)
        if item is None:
            stats["failed"].append(tmdb_id)
            continue
        stats["works"] += 1
        for language in LANGUAGES:
            if language in saved.get(tmdb_id, set()):
                continue
            text = (item.get(language) or "").strip()
            if not text or HANGUL.search(text):
                stats["rejected"].append(f"{tmdb_id}:{language}")
                continue
            rows.append([tmdb_id, language, text, "machine"])
            saved.setdefault(tmdb_id, set()).add(language)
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
    print(f"번역 완료 작품 {stats['works']}편, 저장한 행 {stats['rows']}개", file=sys.stderr)
    print(f"사용 토큰: 입력 {stats['tokens_in']:,} / 출력(생각 포함) {stats['tokens_out']:,}", file=sys.stderr)
    if stats["failed"]:
        print(f"응답에서 빠진 작품 {len(stats['failed'])}편 (다시 실행하면 재시도): {', '.join(stats['failed'][:20])}",
              file=sys.stderr)
    if stats["rejected"]:
        print(f"번역이 안 된 언어 {len(stats['rejected'])}건: {', '.join(stats['rejected'][:20])}", file=sys.stderr)


if __name__ == "__main__":
    main()
