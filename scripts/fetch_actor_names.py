"""TMDB 에서 배우·감독 이름의 en/zh/ja 표기를 받아 이름 번역 CSV 로 저장한다 (배우 #114, 감독 #116).

사용법:
    python scripts/fetch_actor_names.py <k_video_base.csv> <출력 CSV> [--director]
예시:
    python scripts/fetch_actor_names.py ../K-Wave-Data/K-Video/k_video_base.csv ../K-Wave-Data/K-Video/k_actor_name_translation.csv
    python scripts/fetch_actor_names.py ../K-Wave-Data/K-Video/k_video_base.csv ../K-Wave-Data/K-Video/k_director_name_translation.csv --director
    (--director 를 주면 배우1~N 대신 감독_ID·감독_이름 열을 읽는다. 출력 형식과 언어 규칙은 같다)

준비:
    - TMDB "API Read Access Token" 을 환경변수 TMDB_READ_TOKEN 에 넣는다. 토큰을 코드나 git 에 넣지 않는다.
    - 번체 → 간체 변환에 OpenCC 를 쓴다: pip install opencc-python-reimplemented
규칙 (배우마다 GET /person/{id}/translations 1회):
    - en: en-US 이름 (없으면 en-GB 등 다른 영어권). 한글이 섞인 값은 번역이 아니므로 쓰지 않는다
    - zh: zh-CN(간체) 이름, 없으면 zh-SG, 없으면 zh-TW·zh-HK(번체) 이름을 간체로 바꿔 쓴다. 중국어 이름이 없으면 영어
    - ja: ja-JP 이름, 없으면 영어
    - 영어 이름도 없으면 그 배우는 행을 만들지 않는다 (백엔드가 원문 이름으로 대신 보여 준다)
    - source 에 출처를 남긴다: tmdb:zh-CN / tmdb:zh-TW→간체 변환 / tmdb:en-US 대체 등
"""

import csv
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request

import opencc

API_BASE = "https://api.themoviedb.org/3"
REQUEST_INTERVAL_SECONDS = 0.05
MAX_ATTEMPTS = 3
MAX_ACTOR_COLUMNS = 20
OUTPUT_HEADER = ["tmdb_person_id", "name_ko", "language", "name", "source"]
HANGUL = re.compile("[가-힣]")

ENGLISH_REGIONS = ["US", "GB", "AU", "CA"]
SIMPLIFIED_REGIONS = ["CN", "SG"]
TRADITIONAL_REGIONS = ["TW", "HK"]
TO_SIMPLIFIED = opencc.OpenCC("t2s")


def main():
    args = [arg for arg in sys.argv[1:] if arg != "--director"]
    director = "--director" in sys.argv[1:]
    if len(args) != 2:
        print(__doc__, file=sys.stderr)
        sys.exit(1)
    token = os.environ.get("TMDB_READ_TOKEN", "").strip()
    if not token:
        print("환경변수 TMDB_READ_TOKEN 이 비어 있습니다.", file=sys.stderr)
        sys.exit(1)

    people = read_directors(args[0]) if director else read_actors(args[0])
    rows, failures, no_english = collect_rows(people, token)
    write_rows(args[1], rows)
    print_summary(len(people), rows, failures, no_english, "감독" if director else "배우")


# 기본 CSV 의 배우1~N 열에서 (TMDB 인물 ID, 한국어 이름) 을 중복 없이 모은다 (처음 나온 이름 기준)
def read_actors(path):
    actors = {}
    with open(path, encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            for i in range(1, MAX_ACTOR_COLUMNS + 1):
                person_id = (row.get(f"배우{i}_ID") or "").strip()
                name = (row.get(f"배우{i}_이름") or "").strip()
                if person_id.isdigit() and name and person_id not in actors:
                    actors[person_id] = name
    return sorted(actors.items(), key=lambda item: int(item[0]))


# 기본 CSV 의 감독_ID·감독_이름 열에서 (TMDB 인물 ID, 한국어 이름) 을 중복 없이 모은다 (처음 나온 이름 기준)
def read_directors(path):
    directors = {}
    with open(path, encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            person_id = (row.get("감독_ID") or "").strip()
            name = (row.get("감독_이름") or "").strip()
            if person_id.isdigit() and name and person_id not in directors:
                directors[person_id] = name
    return sorted(directors.items(), key=lambda item: int(item[0]))


def collect_rows(actors, token):
    rows, failures, no_english = [], [], []
    for index, (person_id, name_ko) in enumerate(actors, start=1):
        translations = fetch_translations(person_id, token)
        if translations is None:
            failures.append(person_id)
        else:
            actor_rows = to_rows(person_id, name_ko, translations)
            if not actor_rows:
                no_english.append(person_id)
            rows.extend(actor_rows)
        if index % 200 == 0:
            print(f"  {index}/{len(actors)} 처리", file=sys.stderr)
        time.sleep(REQUEST_INTERVAL_SECONDS)
    return rows, failures, no_english


# TMDB 인물 translations API 를 부른다. 끝내 실패하면 None
def fetch_translations(person_id, token):
    request = urllib.request.Request(
        f"{API_BASE}/person/{person_id}/translations",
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


# 한 배우의 번역 목록에서 en/zh/ja 행을 만든다. 영어 이름이 없으면 빈 목록
def to_rows(person_id, name_ko, translations):
    english = first_name(translations, "en", ENGLISH_REGIONS)
    if not english:
        return []
    english_name, english_region = english
    rows = [[person_id, name_ko, "en", english_name, f"tmdb:en-{english_region}"]]

    simplified = first_name(translations, "zh", SIMPLIFIED_REGIONS)
    traditional = first_name(translations, "zh", TRADITIONAL_REGIONS)
    if simplified:
        rows.append([person_id, name_ko, "zh", simplified[0], f"tmdb:zh-{simplified[1]}"])
    elif traditional:
        rows.append([person_id, name_ko, "zh", TO_SIMPLIFIED.convert(traditional[0]),
                     f"tmdb:zh-{traditional[1]}→간체 변환"])
    else:
        rows.append([person_id, name_ko, "zh", english_name, f"tmdb:en-{english_region} 대체"])

    japanese = first_name(translations, "ja", ["JP"])
    if japanese:
        rows.append([person_id, name_ko, "ja", japanese[0], "tmdb:ja-JP"])
    else:
        rows.append([person_id, name_ko, "ja", english_name, f"tmdb:en-{english_region} 대체"])
    return rows


# 언어·지역 우선순위대로 처음 나오는 이름과 그 지역. 한글이 섞인 값(번역이 아닌 원문)은 건너뛴다
def first_name(translations, language, regions):
    for region in regions:
        for t in translations:
            if t.get("iso_639_1") != language or t.get("iso_3166_1") != region:
                continue
            name = " ".join((t.get("data", {}).get("name") or "").split())
            if name and not HANGUL.search(name):
                return name, region
    return None


def write_rows(path, rows):
    with open(path, "w", encoding="utf-8-sig", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(OUTPUT_HEADER)
        writer.writerows(rows)


def print_summary(actor_count, rows, failures, no_english, role="배우"):
    print(f"{role} {actor_count}명 → 번역 행 {len(rows)}개", file=sys.stderr)
    for language in ("en", "zh", "ja"):
        sources = {}
        for row in rows:
            if row[2] == language:
                sources[row[4]] = sources.get(row[4], 0) + 1
        print(f"  {language}: {dict(sorted(sources.items(), key=lambda kv: -kv[1]))}", file=sys.stderr)
    if no_english:
        print(f"영어 이름이 없어 뺀 {role} {len(no_english)}명: {', '.join(no_english[:20])}"
              + (" ..." if len(no_english) > 20 else ""), file=sys.stderr)
    if failures:
        print(f"TMDB 에서 찾지 못한 {role} {len(failures)}명: {', '.join(failures[:20])}"
              + (" ..." if len(failures) > 20 else ""), file=sys.stderr)


if __name__ == "__main__":
    main()
