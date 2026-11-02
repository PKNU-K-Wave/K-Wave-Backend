"""iTunes 국가별 스토어에서 곡 제목·아티스트 이름의 공식 en/zh/ja 표기를 받아 번역 CSV 로 저장한다.

사용법:
    python scripts/fetch_itunes_translations.py <K-Wave-Data 폴더> [songs|artists|fill]
예시:
    python scripts/fetch_itunes_translations.py ../K-Wave-Data            (곡·아티스트 모두, 15~20분)
    python scripts/fetch_itunes_translations.py ../K-Wave-Data artists    (아티스트만)
    python scripts/fetch_itunes_translations.py ../K-Wave-Data fill       (iTunes 조회 없이 기존 곡 번역 CSV 의 빈 언어만 채움)

읽는 파일: K-Pop/k_music_final.csv, K-Pop/k_ost.csv, K-Pop/k_music_artist.csv, K-Pop/k_ost_artist.csv
만드는 파일: K-Pop/k_song_translation.csv, K-Pop/k_artist_name_translation.csv

규칙:
    - en 은 미국, ja 는 일본 스토어의 공식 표기를 쓴다.
    - zh 는 중국 본토 스토어를 먼저 쓰고, 없으면 대만 스토어 표기를 간체로 바꿔 쓴다.
      (간체 변환에는 OpenCC 가 필요하다: pip install opencc-python-reimplemented. 없으면 본토 스토어만 쓴다)
    - 스토어 표기에 한글이 남아 있거나 표기가 없으면 그 언어 행을 만들지 않는다 (백엔드가 한국어로 대신 보여 준다).
    - 스토어에 없는 곡 제목은 다음 순서로 채운다.
        1) 원제에 한글이 없으면 원제를 그대로 쓴다 (원래 영어 제목인 곡이 "번역 준비 중"으로 보이지 않게)
        2) en 이 없으면 데이터의 공식 영문 제목(title_en) → 일본·중국 스토어의 로마자 제목
        3) ja·zh 가 없으면 영어 공식 제목 (일본·중국 음원 사이트도 K-pop 곡을 영어 제목으로 많이 올린다)
    - 아티스트 이름은 데이터의 공식 영문 활동명(artist_name_en) → 원래 이름이 이미 로마자면 그 이름 → iTunes 표기 순으로 쓴다.
      iTunes 아티스트 ID 가 다른 아티스트를 가리키거나(Epik High → LEEHI) 합작 아티스트는 첫 사람 이름만 주는 경우가 있고,
      일본·중국 스토어도 현지 표기 대신 영문 이름을 주기 때문에 iTunes 는 마지막 수단으로만 쓴다. 세 언어 모두 같은 이름이다.
API 키가 필요 없다. 파이썬 표준 라이브러리(+ 선택 OpenCC)만 쓴다.
"""

import csv
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request

LOOKUP_URL = "https://itunes.apple.com/lookup"
BATCH_SIZE = 150
# iTunes 는 분당 20회 정도로 호출을 제한한다
REQUEST_INTERVAL_SECONDS = 3.2
MAX_ATTEMPTS = 4
HANGUL = re.compile("[가-힣ㄱ-ㅎㅏ-ㅣ]")
KANA = re.compile("[぀-ヿ]")
# 한글·가나·한자·전각 문자. 하나도 없으면 로마자 제목으로 본다
NON_LATIN = re.compile("[가-힣ㄱ-ㅎㅏ-ㅣ぀-ヿ㐀-鿿＀-￯]")
# 스토어에 없는 언어를 채울 때 쓰는 출처. fill 을 다시 돌리면 이 행들은 지우고 새로 채운다
FILLED_SOURCES = {"original", "title_en", "official_en"}

# 언어별로 볼 스토어 순서. 대만 스토어 표기는 간체로 바꿔 쓴다
STORES = {
    "en": ["us"],
    "ja": ["jp"],
    "zh": ["cn", "tw"],
}
CONVERTED_STORES = {"tw"}

SONG_HEADER = ["music_id", "language", "title", "source"]
ARTIST_HEADER = ["artist_id", "language", "name", "source"]

try:
    from opencc import OpenCC
    TO_SIMPLIFIED = OpenCC("t2s")
except ImportError:
    TO_SIMPLIFIED = None


def main():
    if len(sys.argv) not in (2, 3) or (len(sys.argv) == 3 and sys.argv[2] not in ("songs", "artists", "fill")):
        print(__doc__, file=sys.stderr)
        sys.exit(1)
    data_dir = os.path.join(sys.argv[1], "K-Pop")
    target = sys.argv[2] if len(sys.argv) == 3 else "all"

    if target in ("all", "songs"):
        if TO_SIMPLIFIED is None:
            print("OpenCC 가 없어 중국어는 본토 스토어만 씁니다 (pip install opencc-python-reimplemented).", file=sys.stderr)
        songs = read_songs(data_dir)
        song_names = fetch_names([i for i, _ in songs], "track", "trackId", "trackName")
        song_rows = fill_song_gaps(to_rows(songs, song_names), read_song_titles(data_dir))
        write_rows(os.path.join(data_dir, "k_song_translation.csv"), SONG_HEADER, song_rows)
        print_summary("곡", len(songs), song_rows)

    if target == "fill":
        path = os.path.join(data_dir, "k_song_translation.csv")
        store_rows = [[row[h] for h in SONG_HEADER] for row in read_csv(path) if row["source"] not in FILLED_SOURCES]
        titles = read_song_titles(data_dir)
        song_rows = fill_song_gaps(store_rows, titles)
        write_rows(path, SONG_HEADER, song_rows)
        print_summary("곡", len(titles), song_rows)

    if target in ("all", "artists"):
        artists, known_names = read_artists(data_dir)
        # 데이터에 로마자 이름이 없는 아티스트만 iTunes 에서 찾는다
        missing = [i for i, artist_id in artists if artist_id not in known_names]
        store_names = fetch_names(missing, "artist", "artistId", "artistName")
        artist_rows = to_artist_rows(artists, known_names, store_names)
        write_rows(os.path.join(data_dir, "k_artist_name_translation.csv"), ARTIST_HEADER, artist_rows)
        print_summary("아티스트", len(artists), artist_rows)


# 일반 곡 + OST 의 [(iTunes 곡 ID, music_id)]. 같은 music_id 는 한 번만 (같은 iTunes 곡을 여러 music_id 가 가리킬 수 있다)
def read_songs(data_dir):
    songs, seen = [], set()
    for name in ("k_music_final.csv", "k_ost.csv"):
        for row in read_csv(os.path.join(data_dir, name)):
            music_id, itunes_id = row["music_id"].strip(), row["itunes_track_id"].strip()
            if music_id and itunes_id.isdigit() and music_id not in seen:
                seen.add(music_id)
                songs.append((itunes_id, music_id))
    return songs


# 일반 아티스트 + OST 아티스트의 [(iTunes 아티스트 ID 또는 빈 값, artist_id)],
# {artist_id: 데이터에 있는 로마자 이름 (artist_name_en, 없으면 이미 로마자인 artist_name)}
def read_artists(data_dir):
    artists, known_names = [], {}
    for name in ("k_music_artist.csv", "k_ost_artist.csv"):
        for row in read_csv(os.path.join(data_dir, name)):
            artist_id = row["artist_id"].strip()
            itunes_id = (row.get("itunes_id") or "").strip()
            artists.append((itunes_id if itunes_id.isdigit() else "", artist_id))
            for column in ("artist_name_en", "artist_name"):
                value = (row.get(column) or "").strip()
                if value and not HANGUL.search(value):
                    known_names[artist_id] = (value, column)
                    break
    return artists, known_names


# {music_id: (원제, 공식 영문 제목)}. 일반 곡 + OST, 같은 music_id 는 처음 것만
def read_song_titles(data_dir):
    titles = {}
    for name in ("k_music_final.csv", "k_ost.csv"):
        for row in read_csv(os.path.join(data_dir, name)):
            music_id = row["music_id"].strip()
            if music_id and music_id not in titles:
                titles[music_id] = (row["title"].strip(), (row.get("title_en") or "").strip())
    return titles


def read_csv(path):
    with open(path, encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


# 스토어마다 iTunes ID 묶음을 조회해 {스토어: {iTunes ID: 표기}} 를 만든다
def fetch_names(itunes_ids, wrapper_type, id_key, name_key):
    lookup_ids = sorted({i for i in itunes_ids if i.isdigit()})
    stores = sorted({store for stores in STORES.values() for store in stores})
    names = {store: {} for store in stores}
    for store in stores:
        if store in CONVERTED_STORES and TO_SIMPLIFIED is None:
            continue
        for start in range(0, len(lookup_ids), BATCH_SIZE):
            batch = lookup_ids[start:start + BATCH_SIZE]
            for result in lookup(batch, store):
                if result.get("wrapperType") == wrapper_type and result.get(name_key):
                    names[store][str(result.get(id_key))] = result[name_key].strip()
            print(f"  [{store}] {wrapper_type} {min(start + BATCH_SIZE, len(lookup_ids))}/{len(lookup_ids)}",
                  file=sys.stderr)
    return names


# iTunes Lookup API 를 부른다. 끝내 실패하면 빈 목록
def lookup(ids, store):
    url = f"{LOOKUP_URL}?id={','.join(ids)}&country={store}"
    for attempt in range(1, MAX_ATTEMPTS + 1):
        time.sleep(REQUEST_INTERVAL_SECONDS)
        try:
            with urllib.request.urlopen(url, timeout=30) as response:
                return json.loads(response.read().decode("utf-8")).get("results", [])
        except urllib.error.HTTPError as e:
            # 403/429 는 호출 제한이라 더 오래 쉬고 다시 시도한다
            time.sleep(30 * attempt if e.code in (403, 429) else attempt)
        except (urllib.error.URLError, TimeoutError):
            time.sleep(attempt)
    print(f"  [{store}] 조회 실패: {ids[0]} 외 {len(ids) - 1}개", file=sys.stderr)
    return []


# 곡마다 언어별 스토어 표기를 골라 CSV 행으로 만든다
def to_rows(targets, names):
    rows = []
    for itunes_id, target_id in targets:
        for language, stores in STORES.items():
            value, source = pick(itunes_id, stores, names)
            if value is not None:
                rows.append([target_id, language, value, source])
    return rows


# 스토어 표기 행에 빈 언어를 채워 곡 순서·언어 순서(en, ja, zh)로 다시 정렬한다
def fill_song_gaps(store_rows, titles):
    by_song = {}
    for music_id, language, title, source in store_rows:
        by_song.setdefault(music_id, {})[language] = (title, source)

    rows = []
    for music_id, (original, title_en) in titles.items():
        found = by_song.get(music_id, {})
        filled = dict(found)
        for language in STORES:
            if language not in filled and original and not HANGUL.search(original):
                filled[language] = (original, "original")
        if "en" not in filled:
            filled["en"] = english_title(title_en, found)
        for language in ("ja", "zh"):
            if language not in filled and filled["en"] is not None:
                filled[language] = (filled["en"][0], "official_en")
        rows.extend([music_id, language, *filled[language]] for language in STORES if filled.get(language))
    return rows


# 공식 영문 제목(title_en) → 일본·중국 스토어의 로마자 제목 순으로 영어 제목을 고른다. 없으면 None
def english_title(title_en, found):
    if title_en and not HANGUL.search(title_en):
        return title_en, "title_en"
    for language in ("ja", "zh"):
        if language in found and not NON_LATIN.search(found[language][0]):
            return found[language]
    return None


# 아티스트마다 데이터의 로마자 이름 → 미국 스토어 표기 순으로 골라 세 언어 모두 같은 이름으로 쓴다
def to_artist_rows(artists, known_names, store_names):
    rows = []
    for itunes_id, artist_id in artists:
        if artist_id in known_names:
            value, source = known_names[artist_id]
        else:
            value, source = pick(itunes_id, ["us"], store_names)
        if value is not None:
            rows.extend([artist_id, language, value, source] for language in STORES)
    return rows


# 스토어 순서대로 보며 한글이 없는 첫 표기를 고른다. 대만 스토어 표기는 간체로 바꾼다
def pick(itunes_id, stores, names):
    for store in stores:
        value = names.get(store, {}).get(itunes_id)
        if not value:
            continue
        # 일본어 제목(가나가 섞인 것)은 한자를 간체로 바꾸면 글자가 깨지므로 그대로 둔다 (頃 → 顷 방지)
        if store in CONVERTED_STORES and not KANA.search(value):
            value = TO_SIMPLIFIED.convert(value)
        if not HANGUL.search(value):
            return value, f"itunes_{store}"
    return None, None


def write_rows(path, header, rows):
    with open(path, "w", encoding="utf-8-sig", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(header)
        writer.writerows(rows)


def print_summary(label, count, rows):
    by_language = {language: sum(1 for row in rows if row[1] == language) for language in STORES}
    by_source = {}
    for row in rows:
        by_source[row[3]] = by_source.get(row[3], 0) + 1
    print(f"{label} {count}개 → 번역 행 {len(rows)}개 {by_language} 출처 {by_source}", file=sys.stderr)


if __name__ == "__main__":
    main()
