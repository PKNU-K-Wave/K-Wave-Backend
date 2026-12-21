"""작품 촬영지 목록을 K-Wave-Data CSV 로 만든다 (#173).

사용법:
    python scripts/build_filming_locations.py <연계정보-데이터 경로> <K-Wave-Data 경로>
입력 (연계정보-데이터):
    2_촬영지.csv          영화 72곳 (한국영상자료원 영화 로케이션 촬영이력, 관광지·명장면 촬영지만)
    2-1_드라마_촬영지.csv  드라마 443곳 (Gemini + 구글 검색, 검색 근거가 있는 곳만)
출력 (K-Wave-Data):
    K-Video/k_video_filming_location.csv
        tmdb_id, video_title, place_name, place_name_en, region, scene, latitude, longitude, image_url, map_url
        place_name_en 은 번역 스크립트가 참고하는 영어 이름 후보 (서버는 안 씀)

정리:
    - 지역은 시·도로 통일한다 (원본은 'Seoul', 'Gyeonggi-do (Suwon)', '서울 종로구', 'Pohang' 처럼 제각각)
    - 드라마 촬영지는 관광공사 관광지와 이름이 같으면 사진·좌표를 붙였는데, 관광지의 시·도가 촬영지 지역과
      다르면 다른 곳을 잘못 붙인 것이라 사진·좌표·영어 이름을 뗀다 (오징어 게임 '남산공원'(서울) → 경남 고성 남산공원)
    - 영어 이름 후보에서 괄호 속 한글·[슬로시티] 같은 꼬리표를 지운다
    - 사진 주소는 https 로, 좌표가 없으면 지도 링크는 '장소 이름 + 시·도' 구글맵 검색
파이썬 표준 라이브러리만 쓴다.
"""

import csv
import os
import re
import sys
import urllib.parse

OUTPUT_HEADER = ["tmdb_id", "video_title", "place_name", "place_name_en", "region", "scene",
                 "latitude", "longitude", "image_url", "map_url"]

# 시·도: 화면에 보이는 이름 (ko, en, ja, zh)과 원본 지역·주소에서 찾을 낱말 (긴 낱말부터 찾는다)
REGIONS = {
    "서울": ({"en": "Seoul", "ja": "ソウル", "zh": "首尔"}, ["seoul", "서울"]),
    "부산": ({"en": "Busan", "ja": "釜山", "zh": "釜山"}, ["busan", "부산"]),
    "대구": ({"en": "Daegu", "ja": "大邱", "zh": "大邱"}, ["daegu", "대구"]),
    "인천": ({"en": "Incheon", "ja": "仁川", "zh": "仁川"}, ["incheon", "인천"]),
    "광주": ({"en": "Gwangju", "ja": "光州", "zh": "光州"}, ["gwangju", "광주광역시"]),
    "대전": ({"en": "Daejeon", "ja": "大田", "zh": "大田"}, ["daejeon", "대전"]),
    "울산": ({"en": "Ulsan", "ja": "蔚山", "zh": "蔚山"}, ["ulsan", "울산"]),
    "세종": ({"en": "Sejong", "ja": "世宗", "zh": "世宗"}, ["sejong", "세종"]),
    "경기": ({"en": "Gyeonggi-do", "ja": "京畿道", "zh": "京畿道"}, ["gyeonggi", "경기"]),
    "강원": ({"en": "Gangwon-do", "ja": "江原道", "zh": "江原道"}, ["gangwon", "강원"]),
    "충북": ({"en": "Chungcheongbuk-do", "ja": "忠清北道", "zh": "忠清北道"},
           ["chungcheongbuk", "chungbuk", "충청북도", "충북", "chungju", "danyang", "cheongju"]),
    "충남": ({"en": "Chungcheongnam-do", "ja": "忠清南道", "zh": "忠清南道"},
           ["chungcheongnam", "chungnam", "충청남도", "충남", "dangjin", "gongju", "taean", "cheonan", "부여"]),
    "전북": ({"en": "Jeonbuk-do", "ja": "全羅北道", "zh": "全罗北道"},
           ["jeollabuk", "jeonbuk", "전라북도", "전북", "jeonju", "jeongeup", "gunsan", "iksan", "gochang"]),
    "전남": ({"en": "Jeollanam-do", "ja": "全羅南道", "zh": "全罗南道"},
           ["jeollanam", "jeonnam", "전라남도", "전남", "suncheon", "yeosu", "mokpo", "damyang"]),
    "경북": ({"en": "Gyeongsangbuk-do", "ja": "慶尚北道", "zh": "庆尚北道"},
           ["gyeongsangbuk", "gyeongbuk", "경상북도", "경북", "pohang", "andong", "gyeongju", "mungyeong"]),
    "경남": ({"en": "Gyeongsangnam-do", "ja": "慶尚南道", "zh": "庆尚南道"},
           ["gyeongsangnam", "gyeongnam", "경상남도", "경남", "geoje", "changwon", "tongyeong", "namhae"]),
    "제주": ({"en": "Jeju-do", "ja": "済州道", "zh": "济州道"}, ["jeju", "제주"]),
}
_KEYWORDS = sorted(((word, region) for region, (_, words) in REGIONS.items() for word in words),
                   key=lambda pair: -len(pair[0]))
HANGUL = re.compile("[가-힣]")


def main():
    if len(sys.argv) != 3:
        print(__doc__, file=sys.stderr)
        sys.exit(1)
    source_dir, data_dir = sys.argv[1], sys.argv[2]
    rows, dropped = build(read_csv(os.path.join(source_dir, "2_촬영지.csv")),
                          read_csv(os.path.join(source_dir, "2-1_드라마_촬영지.csv")))
    output = os.path.join(data_dir, "K-Video", "k_video_filming_location.csv")
    with open(output, "w", encoding="utf-8-sig", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(OUTPUT_HEADER)
        writer.writerows([row[key] for key in OUTPUT_HEADER] for row in rows)
    works = len({row["tmdb_id"] for row in rows})
    print(f"촬영지 {len(rows)}곳 · 작품 {works}편 → {output}", file=sys.stderr)
    print(f"사진 {sum(1 for r in rows if r['image_url'])}곳, 좌표 {sum(1 for r in rows if r['latitude'])}곳", file=sys.stderr)
    print(f"관광지 매칭을 뗀 곳 {len(dropped)}곳: {dropped}", file=sys.stderr)


def read_csv(path):
    with open(path, encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


# 영화 → 드라마 순으로 합친다. [정리된 행], [관광지 매칭을 뗀 곳 이름]
def build(movie_rows, drama_rows):
    rows, dropped = [], []
    for row in movie_rows:
        rows.append(place(row["tmdb_id"], row["video_title"], row["place_name"], row["place_name_en"],
                          region_of(row["sido"]) or region_of(row["address"]), row["scene"],
                          row["lat"], row["lng"], row["image"]))
    for row in drama_rows:
        claimed = region_of(row["region"])
        matched = address_regions(row["address"]) if row["tourist_content_id"].strip() else set()
        reason = wrong_match_reason(row, claimed, matched)
        if reason:
            dropped.append(f"{row['video_title']} {row['place_name']} ({reason})")
            rows.append(place(row["tmdb_id"], row["video_title"], row["place_name"], "", claimed, row["scene"],
                              "", "", ""))
            continue
        rows.append(place(row["tmdb_id"], row["video_title"], row["place_name"], row["place_name_en"],
                          claimed or next(iter(sorted(matched)), None) or region_of(row["place_name"]), row["scene"],
                          row["lat"], row["lng"], row["image"]))
    return dedupe([row for row in rows if row["place_name"]]), dropped


# 관광지 매칭이 다른 곳을 붙인 것 같으면 이유, 아니면 None
def wrong_match_reason(row, claimed, matched):
    if not matched:
        return None
    if claimed and claimed not in matched:
        return f"{claimed}≠{'/'.join(sorted(matched))}"
    tourist = tourist_name(row["place_name_en"])
    if "병원" in tourist and "병원" not in row["place_name"]:
        return f"병원: {tourist}"
    if (row["video_title"].strip(), row["place_name"].strip()) in WRONG_MATCHES:
        return f"다른 곳: {tourist}"
    return None


# 이름이 겹쳐 관광지가 붙었지만 다른 곳인 것 (사람이 확인함)
WRONG_MATCHES = {("W(더블유)", "달콤커피 광화문점")}  # 카페인데 광화문(문)이 붙음


# 'Gwangju National Museum (국립광주박물관)' → '국립광주박물관'
def tourist_name(name_en):
    found = re.search(r"\((.*[가-힣].*)\)\s*$", name_en or "")
    return found.group(1) if found else ""


# 관광지 주소의 시·도. 관광공사 영어 주소는 광주를 'Jeonnam-Gwangju Special Metropolitan City' 로 적어 둘 다로 본다
def address_regions(address):
    tail = last_part(address).lower()
    if "jeonnam-gwangju" in tail:
        return {"광주", "전남"}
    region = region_of(tail)
    return {region} if region else set()


def place(tmdb_id, title, name, name_en, region, scene, lat, lng, image):
    name = name.strip()
    lat, lng = lat.strip(), lng.strip()
    return {
        "tmdb_id": tmdb_id.strip(), "video_title": title.strip(), "place_name": name,
        "place_name_en": clean_english(name_en), "region": region or "",
        "scene": clean_scene(scene), "latitude": lat if lng else "", "longitude": lng if lat else "",
        "image_url": https(image), "map_url": map_url(name, region, lat, lng),
    }


# 같은 작품에 같은 장소 이름이 두 번 나오면 앞의 것만 (적재 키가 작품 + 장소 이름)
def dedupe(rows):
    seen, result = set(), []
    for row in rows:
        key = (row["tmdb_id"], row["place_name"])
        if key not in seen:
            seen.add(key)
            result.append(row)
    return result


# 원본 지역·주소 글에서 시·도를 찾는다. 못 찾으면 None ('Seoul/Gyeonggi-do' 처럼 둘이면 앞에 나온 것)
def region_of(text):
    lowered = (text or "").strip().lower()
    if not lowered:
        return None
    found = [(lowered.find(word), region) for word, region in _KEYWORDS if word in lowered]
    return min(found)[1] if found else None


# 영어 주소의 마지막 부분 ('..., Jeonju-si, Jeonbuk-do' → 'Jeonbuk-do'). 한국어 주소는 그대로
def last_part(address):
    address = (address or "").strip()
    return address.rsplit(",", 1)[-1] if "," in address else address


# 'Jeonju Hanok Village [Slow City] (전북 전주 한옥마을 [슬로시티])' → 'Jeonju Hanok Village'
def clean_english(name):
    name = (name or "").strip()
    cut = re.search(r"\s*\([^)]*[가-힣]", name)
    if cut:
        name = name[:cut.start()]
    name = re.sub(r"\s*\[[^\]]*\]", "", name).strip()
    return "" if HANGUL.search(name) else name


def clean_scene(scene):
    return re.sub(r"\s+", " ", (scene or "")).strip().rstrip(",").strip()


def https(url):
    url = (url or "").strip()
    return "https://" + url[len("http://"):] if url.startswith("http://") else url


def map_url(name, region, lat, lng):
    if lat and lng:
        return "https://www.google.com/maps/search/?api=1&query=" + urllib.parse.quote(f"{lat},{lng}")
    query = f"{name} {REGIONS[region][0]['en']}" if region else name
    return "https://www.google.com/maps/search/?api=1&query=" + urllib.parse.quote(query)


if __name__ == "__main__":
    main()
