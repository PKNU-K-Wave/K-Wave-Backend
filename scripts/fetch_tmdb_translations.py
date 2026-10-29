"""TMDB 에서 영상 작품의 공식 en/zh/ja 제목·줄거리를 받아 번역 CSV 로 저장한다.

사용법:
    python scripts/fetch_tmdb_translations.py <k_video_base.csv> <출력 CSV>
예시:
    python scripts/fetch_tmdb_translations.py ../K-Wave-Data/K-Video/k_video_base.csv ../K-Wave-Data/K-Video/k_video_translation.csv

준비: TMDB "API Read Access Token" 을 환경변수 TMDB_READ_TOKEN 에 넣는다. 토큰을 코드나 git 에 넣지 않는다.
규칙:
    - 언어마다 TMDB 공식 번역을 쓴다. 제목 번역이 없고 줄거리만 있으면 제목은 한국어 원제를 쓴다.
    - 제목·줄거리 번역이 모두 없으면 그 언어 행을 만들지 않는다 (백엔드가 한국어로 대신 보여 준다).
    - 중국어는 간체(CN, SG)를 먼저 쓰고, 없으면 번체(TW, HK)를 쓴다.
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

API_BASE = "https://api.themoviedb.org/3"
REQUEST_INTERVAL_SECONDS = 0.05
MAX_ATTEMPTS = 3
OUTPUT_HEADER = ["tmdb_id", "language", "title", "description", "source"]
HANGUL = re.compile("[가-힣]")

# 언어별로 먼저 쓸 지역 순서. 중국어는 간체 지역을 먼저 둔다
REGION_PRIORITY = {
    "en": ["US", "GB", "AU", "CA"],
    "zh": ["CN", "SG", "TW", "HK"],
    "ja": ["JP"],
}


def main():
    if len(sys.argv) != 3:
        print(__doc__, file=sys.stderr)
        sys.exit(1)
    token = os.environ.get("TMDB_READ_TOKEN", "").strip()
    if not token:
        print("환경변수 TMDB_READ_TOKEN 이 비어 있습니다.", file=sys.stderr)
        sys.exit(1)

    works = read_works(sys.argv[1])
    rows, failures = collect_rows(works, token)
    write_rows(sys.argv[2], rows)
    print_summary(len(works), rows, failures)


# 기본 CSV 에서 (TMDB ID, 영화/TV 구분, 한국어 원제) 목록을 읽는다
def read_works(path):
    with open(path, encoding="utf-8-sig", newline="") as f:
        return [
            (row["ID"].strip(), "tv" if row["대분류"].strip() == "TV" else "movie", row["제목"].strip())
            for row in csv.DictReader(f)
            if row["ID"].strip().isdigit()
        ]


# 작품마다 TMDB 번역을 받아 CSV 행으로 바꾼다
def collect_rows(works, token):
    rows, failures = [], []
    for index, (tmdb_id, media_type, korean_title) in enumerate(works, start=1):
        translations = fetch_translations(media_type, tmdb_id, token)
        if translations is None:
            failures.append(tmdb_id)
        else:
            rows.extend(to_rows(tmdb_id, korean_title, translations))
        if index % 100 == 0:
            print(f"  {index}/{len(works)} 처리", file=sys.stderr)
        time.sleep(REQUEST_INTERVAL_SECONDS)
    return rows, failures


# TMDB translations API 를 부른다. 끝내 실패하면 None
def fetch_translations(media_type, tmdb_id, token):
    request = urllib.request.Request(
        f"{API_BASE}/{media_type}/{tmdb_id}/translations",
        headers={"Authorization": f"Bearer {token}", "Accept": "application/json"},
    )
    for attempt in range(1, MAX_ATTEMPTS + 1):
        try:
            with urllib.request.urlopen(request, timeout=10) as response:
                return json.load(response).get("translations", [])
        except urllib.error.HTTPError as e:
            if e.code == 404:
                return None
            if e.code == 401:
                print("TMDB 토큰이 올바르지 않습니다 (401).", file=sys.stderr)
                sys.exit(1)
            time.sleep(attempt)
        except (urllib.error.URLError, TimeoutError):
            time.sleep(attempt)
    return None


# 한 작품의 번역 목록에서 en/zh/ja 행을 만든다
def to_rows(tmdb_id, korean_title, translations):
    rows = []
    for language, regions in REGION_PRIORITY.items():
        candidates = sort_by_region([t for t in translations if t.get("iso_639_1") == language], regions)
        title = first_value(candidates, ("title", "name"))
        description = first_value(candidates, ("overview",))
        if not title and not description:
            continue
        rows.append([tmdb_id, language, title or korean_title, description, "tmdb"])
    return rows


# 우선 지역이 앞에 오도록 정렬한다. 목록에 없는 지역은 뒤로 보낸다
def sort_by_region(candidates, regions):
    return sorted(candidates, key=lambda t: regions.index(t.get("iso_3166_1")) if t.get("iso_3166_1") in regions else len(regions))


# 후보를 순서대로 보며 처음 나오는 번역값을 돌려준다. 한글이 섞인 값은 번역이 아닌 원문이므로 건너뛴다
def first_value(candidates, keys):
    for candidate in candidates:
        data = candidate.get("data", {})
        for key in keys:
            value = (data.get(key) or "").strip()
            if value and not HANGUL.search(value):
                return value
    return ""


def write_rows(path, rows):
    with open(path, "w", encoding="utf-8-sig", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(OUTPUT_HEADER)
        writer.writerows(rows)


def print_summary(work_count, rows, failures):
    by_language = {language: sum(1 for row in rows if row[1] == language) for language in REGION_PRIORITY}
    print(f"작품 {work_count}편 → 번역 행 {len(rows)}개 {by_language}", file=sys.stderr)
    if failures:
        print(f"TMDB 에서 찾지 못한 작품 {len(failures)}편: {', '.join(failures[:20])}"
              + (" ..." if len(failures) > 20 else ""), file=sys.stderr)


if __name__ == "__main__":
    main()
