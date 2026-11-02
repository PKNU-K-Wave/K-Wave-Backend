"""Last.fm 청취자 수로 곡·아티스트 인기 지표를 받아 CSV 로 저장한다.

사용법:
    python scripts/fetch_lastfm_popularity.py <K-Wave-Data 폴더>
예시:
    python scripts/fetch_lastfm_popularity.py ../K-Wave-Data      (처음 약 20분, 캐시가 있으면 몇 초)

읽는 파일: K-Pop/k_music_final.csv, k_ost.csv, k_music_artist.csv, k_ost_artist.csv, k_song_translation.csv
만드는 파일:
    K-Pop/k_song_popularity.csv   (music_id, listeners, lastfm_track)   Last.fm 에서 찾은 곡만
    K-Pop/k_artist_popularity.csv (artist_id, top5_listeners, matched_songs)   곡을 하나라도 찾은 아티스트만

준비: https://www.last.fm/api/account/create 에서 받은 키를 환경변수 LASTFM_API_KEY 에 넣는다. 키를 코드나 git 에 넣지 않는다.
방법:
    - 아티스트마다 이름 후보(공식 영문명·한글명 × Last.fm 자동 보정 있음·없음)의 페이지에서 인기곡 최대 1,000곡을 받는다.
      이름만으로 고르면 다른 가수가 나오거나(god → 외국 밴드 God) 자동 보정이 엉뚱한 페이지로 보내므로(STAYC → Stay-C)
      후보 페이지를 모두 보고, 우리 곡과 제목이 맞는 곡만 인정한다.
    - 곡 제목은 원제·공식 영문 제목·영어 번역을 괄호 안팎으로 나눠 비교한다 ("선인장 (CACTUS)" → 선인장, CACTUS).
      버전 표시(Japanese Ver., Remix, Inst., Live 등)가 있는 곡은 괄호까지 통째로 같을 때만 인정한다.
    - 우리 곡 여러 개가 Last.fm 의 같은 곡 하나에 맞으면 (원곡 + 일본어판·특별판) 제목이 가장 정확한 곡 하나만 인정한다.
    - 아티스트 인기는 Last.fm 페이지 청취자 수가 아니라 상위 5곡 평균 청취자 수다
      (한 아티스트가 여러 페이지로 쪼개져 있거나 이름이 같은 다른 가수와 섞인 페이지가 많아서).
    - 응답은 임시 폴더(kwave_lastfm_cache)에 저장해 다시 실행하면 받은 것은 건너뛴다. 새로 받으려면 그 폴더를 지운다.
파이썬 표준 라이브러리만 쓴다.
"""

import csv
import hashlib
import json
import os
import re
import sys
import tempfile
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request

API_URL = "https://ws.audioscrobbler.com/2.0/"
# Last.fm 은 초당 5회 정도까지 허용한다
REQUEST_INTERVAL_SECONDS = 0.25
MAX_ATTEMPTS = 5
TOP_TRACK_LIMIT = 1000
TOP_SONG_COUNT = 5
CACHE_DIR = os.path.join(tempfile.gettempdir(), "kwave_lastfm_cache")

SONG_HEADER = ["music_id", "listeners", "lastfm_track"]
ARTIST_HEADER = ["artist_id", "top5_listeners", "matched_songs"]

# 버전 표시가 있으면 원곡 인기를 가져가지 않게 괄호까지 통째로만 비교한다
VERSION = re.compile(
    r"\b(ver|version|remix|mix|inst|instrumental|live|acoustic|edit|extended|demo|sped|slowed|"
    r"japanese|english|chinese|korean|orchestra|piano|karaoke|mr)\b|버전|ver\.", re.I)


def main():
    if len(sys.argv) != 2:
        print(__doc__, file=sys.stderr)
        sys.exit(1)
    api_key = os.environ.get("LASTFM_API_KEY", "").strip()
    if not api_key:
        print("환경변수 LASTFM_API_KEY 가 비어 있습니다.", file=sys.stderr)
        sys.exit(1)
    data_dir = os.path.join(sys.argv[1], "K-Pop")
    os.makedirs(CACHE_DIR, exist_ok=True)

    artists = read_artists(data_dir)
    songs = read_songs(data_dir)
    songs_by_artist = {}
    for music_id, song in songs.items():
        songs_by_artist.setdefault(song["artist_id"], []).append(music_id)

    song_rows, artist_rows = [], []
    for index, (artist_id, names) in enumerate(artists.items(), 1):
        artist_songs = {music_id: songs[music_id] for music_id in songs_by_artist.get(artist_id, [])}
        matched = match_artist_songs(names, artist_songs, api_key)
        song_rows.extend([music_id, listeners, track] for music_id, (listeners, track) in matched.items())
        if matched:
            top = sorted((listeners for listeners, _ in matched.values()), reverse=True)[:TOP_SONG_COUNT]
            # 찾은 곡이 5곡보다 적어도 5로 나눠, 곡 한두 개만 뜬 아티스트가 과하게 오르지 않게 한다
            artist_rows.append([artist_id, round(sum(top) / TOP_SONG_COUNT), len(matched)])
        if index % 20 == 0:
            print(f"  아티스트 {index}/{len(artists)}", file=sys.stderr, flush=True)

    write_rows(os.path.join(data_dir, "k_song_popularity.csv"), SONG_HEADER, song_rows)
    write_rows(os.path.join(data_dir, "k_artist_popularity.csv"), ARTIST_HEADER, artist_rows)
    print(f"곡 {len(songs)}개 중 {len(song_rows)}개, 아티스트 {len(artists)}명 중 {len(artist_rows)}명의 인기 지표를 찾았습니다.",
          file=sys.stderr)


# {artist_id: [이름 후보]} 일반 아티스트 + OST 아티스트
def read_artists(data_dir):
    artists = {}
    for name in ("k_music_artist.csv", "k_ost_artist.csv"):
        for row in read_csv(os.path.join(data_dir, name)):
            names = [(row.get("artist_name_en") or "").strip(), row["artist_name"].strip()]
            artists[row["artist_id"].strip()] = list(dict.fromkeys(n for n in names if n))
    return artists


# {music_id: {artist_id, titles}} 일반 곡 + OST. titles 는 원제·공식 영문 제목·영어 번역
def read_songs(data_dir):
    english = {row["music_id"]: row["title"] for row in read_csv(os.path.join(data_dir, "k_song_translation.csv"))
               if row["language"] == "en"}
    songs = {}
    for name in ("k_music_final.csv", "k_ost.csv"):
        for row in read_csv(os.path.join(data_dir, name)):
            music_id = row["music_id"].strip()
            if music_id in songs:
                continue
            titles = [row["title"].strip(), (row.get("title_en") or "").strip(), english.get(music_id, "")]
            songs[music_id] = {"artist_id": row["artist_id"].strip(), "titles": [t for t in titles if t]}
    return songs


# 아티스트의 후보 페이지마다 우리 곡을 맞춰 보고, 곡마다 가장 큰 청취자 수를 고른다. {music_id: (청취자 수, Last.fm 곡 이름)}
def match_artist_songs(names, artist_songs, api_key):
    best = {}
    seen_pages = set()
    for name in names:
        for autocorrect in (1, 0):
            info = call(api_key, method="artist.getinfo", artist=name, autocorrect=autocorrect)
            if "artist" not in info or info["artist"]["name"].lower() in seen_pages:
                continue
            seen_pages.add(info["artist"]["name"].lower())
            top = call(api_key, method="artist.gettoptracks", artist=name, autocorrect=autocorrect, limit=TOP_TRACK_LIMIT)
            tracks = (top.get("toptracks") or {}).get("track") or []
            for music_id, hit in match_page(tracks, artist_songs).items():
                if hit[0] > best.get(music_id, (0, ""))[0]:
                    best[music_id] = hit
    return best


# 한 페이지의 인기곡 목록에서 우리 곡을 찾는다. Last.fm 곡 하나는 우리 곡 하나에만 준다
def match_page(tracks, artist_songs):
    index = {}
    for track in tracks:
        listeners = int(track["listeners"])
        for key in title_keys(track["name"]):
            if listeners > index.get(key, (0, ""))[0]:
                index[key] = (listeners, track["name"])

    hits = {}
    for music_id, song in artist_songs.items():
        found = [index[key] for key in song_keys(song["titles"]) if key in index]
        if found:
            listeners, track = max(found)
            exact = full_key(track) in {full_key(t) for t in song["titles"]}
            hits[music_id] = (listeners, track, exact)

    # 같은 Last.fm 곡에 여러 곡이 맞으면 제목이 통째로 같은 곡 → 제목이 짧은 곡 하나만 남긴다
    owners = {}
    for music_id, (_, track, exact) in hits.items():
        rank = (exact, -len(artist_songs[music_id]["titles"][0]))
        if track not in owners or rank > owners[track][0]:
            owners[track] = (rank, music_id)
    return {music_id: hits[music_id][:2] for _, music_id in owners.values()}


# 제목 비교용 키: 소문자, feat 표기 제거, 괄호 안·밖·전체를 각각, 공백·문장부호 제거
def title_keys(title):
    text = unicodedata.normalize("NFKC", title).lower()
    text = re.sub(r"\s*[\(\[]\s*(feat|ft|with|prod)[^\)\]]*[\)\]]", "", text)
    text = re.sub(r"\s+(feat\.?|ft\.?)\s.*$", "", text)
    parts = ([re.sub(r"[\(\)\[\]]", " ", text)]
             + re.findall(r"[\(\[]([^\)\]]+)[\)\]]", text)
             + [re.sub(r"[\(\[][^\)\]]*[\)\]]", "", text)])
    return {key for key in (re.sub(r"[\W_]+", "", part) for part in parts) if len(key) >= 2}


def full_key(title):
    return re.sub(r"[\W_]+", "", unicodedata.normalize("NFKC", title).lower())


# 우리 곡의 비교 키. 버전 표시가 있는 제목은 통째로만 비교한다
def song_keys(titles):
    keys = set()
    for title in titles:
        if VERSION.search(title):
            if len(full_key(title)) >= 2:
                keys.add(full_key(title))
        else:
            keys |= title_keys(title)
    return keys


# Last.fm API 를 부른다. 응답은 캐시에 저장하고, 끝내 실패하면 빈 응답
def call(api_key, **params):
    name = hashlib.sha1(json.dumps(params, sort_keys=True, ensure_ascii=False).encode()).hexdigest()
    path = os.path.join(CACHE_DIR, name + ".json")
    if os.path.exists(path):
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    url = API_URL + "?" + urllib.parse.urlencode(dict(params, api_key=api_key, format="json"))
    for attempt in range(1, MAX_ATTEMPTS + 1):
        time.sleep(REQUEST_INTERVAL_SECONDS)
        try:
            with urllib.request.urlopen(url, timeout=60) as response:
                body = json.load(response)
            break
        except urllib.error.HTTPError as e:
            body = json.loads(e.read().decode("utf-8", "replace") or "{}")
            # 6: 없는 아티스트. 다시 해도 같으므로 그대로 저장한다
            if body.get("error") == 6:
                break
            if body.get("error") in (10, 26):
                print(f"Last.fm 키 오류: {body.get('message')}", file=sys.stderr)
                sys.exit(1)
            time.sleep(5 * attempt)
        except (urllib.error.URLError, TimeoutError, ValueError):
            time.sleep(5 * attempt)
    else:
        print(f"  조회 실패: {params}", file=sys.stderr)
        return {}
    with open(path, "w", encoding="utf-8") as f:
        json.dump(body, f, ensure_ascii=False)
    return body


def read_csv(path):
    with open(path, encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


def write_rows(path, header, rows):
    with open(path, "w", encoding="utf-8-sig", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(header)
        writer.writerows(rows)


if __name__ == "__main__":
    main()
