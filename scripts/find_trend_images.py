"""유행 아이템 이미지 후보를 위키미디어 공용(Wikimedia Commons)에서 찾아 검수용 CSV 로 저장한다.

사용법:
    python scripts/find_trend_images.py <검색어 CSV> <출력 CSV> [--per-item N]
검색어 CSV 머리글: item_id, query   (한 아이템에 여러 줄 가능, 예: T0005,yellowtail sashimi)
예시:
    python scripts/find_trend_images.py ../K-Wave-Data/K-Trend/k_trend_image_query.csv trend_image_candidates.csv

동작:
    - Commons 파일 검색 → 각 후보의 썸네일 주소(640px), 작성자, 라이선스, 원본 페이지를 저장한다.
    - 자유 라이선스(CC0, Public domain, CC BY, CC BY-SA)만 남긴다. NC·ND 는 뺀다.
    - 결과는 후보일 뿐이다. 사람이 원본 페이지를 열어 보고 고른 한 장을 k_trend_item.csv 의
      image_url, image_author, image_license, image_source_url 에 옮긴다.
파이썬 표준 라이브러리만 쓴다. 키가 필요 없다.
"""

import csv
import html
import json
import re
import sys
import time
import urllib.parse
import urllib.request

API_URL = "https://commons.wikimedia.org/w/api.php"
# Wikimedia 는 식별 가능한 User-Agent 를 요구한다 (개인 정보는 넣지 않는다)
USER_AGENT = "KWaveTrendImageFinder/1.0 (K-culture curation app; https://github.com/PKNU-K-Wave)"
FREE_LICENSE = re.compile(r"^(cc0|public domain|pd|cc by(-sa)? [\d.]+)", re.IGNORECASE)
TAG = re.compile(r"<[^>]+>")
OUTPUT_HEADER = ["item_id", "query", "title", "image_url", "image_author", "image_license", "image_source_url"]


def main():
    args = sys.argv[1:]
    per_item = 5
    if "--per-item" in args:
        index = args.index("--per-item")
        per_item = int(args[index + 1])
        args = args[:index] + args[index + 2:]
    if len(args) != 2:
        print(__doc__, file=sys.stderr)
        sys.exit(1)
    queries = read_queries(args[0])
    rows = []
    for item_id, query in queries:
        found = search(query, per_item)
        print(f"{item_id} '{query}': 자유 라이선스 후보 {len(found)}장", file=sys.stderr)
        rows += [[item_id, query, *candidate] for candidate in found]
        time.sleep(1)
    with open(args[1], "w", encoding="utf-8-sig", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(OUTPUT_HEADER)
        writer.writerows(rows)
    print(f"후보 {len(rows)}장 저장: {args[1]}", file=sys.stderr)


def read_queries(path):
    with open(path, encoding="utf-8-sig", newline="") as f:
        return [(row["item_id"].strip(), row["query"].strip()) for row in csv.DictReader(f)
                if row.get("item_id", "").strip() and row.get("query", "").strip()]


def search(query, limit):
    params = {
        "action": "query", "format": "json", "generator": "search", "gsrnamespace": "6",
        "gsrsearch": f"{query} filetype:bitmap", "gsrlimit": str(limit * 3),
        "prop": "imageinfo", "iiprop": "url|extmetadata", "iiurlwidth": "640",
    }
    request = urllib.request.Request(f"{API_URL}?{urllib.parse.urlencode(params)}", headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(request, timeout=30) as response:
        pages = json.load(response).get("query", {}).get("pages", {})
    candidates = []
    for page in sorted(pages.values(), key=lambda p: p.get("index", 0)):
        info = (page.get("imageinfo") or [{}])[0]
        meta = info.get("extmetadata", {})
        license_name = plain(meta.get("LicenseShortName", {}).get("value", ""))
        if not FREE_LICENSE.match(license_name) or re.search(r"\b(nc|nd)\b", license_name, re.IGNORECASE):
            continue
        author = plain(meta.get("Artist", {}).get("value", "")) or "unknown"
        # 썸네일 주소에 붙는 추적용 쿼리(?utm_...)는 뗀다
        image_url = (info.get("thumburl") or info.get("url", "")).split("?")[0]
        candidates.append([page.get("title", ""), image_url, author,
                           license_name, info.get("descriptionurl", "")])
        if len(candidates) >= limit:
            break
    return candidates


# 메타데이터의 HTML 태그를 지우고 공백을 정리한다
def plain(value):
    return re.sub(r"\s+", " ", html.unescape(TAG.sub("", value))).strip()


if __name__ == "__main__":
    main()
