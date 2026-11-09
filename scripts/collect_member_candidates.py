"""그룹 멤버와 멤버 사진 후보를 여러 곳에서 모아 검수용 JSON 으로 저장한다.

사용법:
    python scripts/collect_member_candidates.py <K-Wave-Data 폴더> <출력 폴더> [--limit N]
예시:
    python scripts/collect_member_candidates.py ../K-Wave-Data ./member-review --limit 3

읽는 파일: K-Pop/k_music_artist.csv (솔로로 표시된 아티스트는 뺀다)
만드는 파일: <출력 폴더>/member_candidates.json   (scripts/build_member_review.py 가 검수 페이지로 만든다)

출처:
    - MusicBrainz: 그룹·개인 구분, 멤버와 탈퇴 여부, 활동명. 키 없음 (초당 1회)
    - 위키데이터: 그룹 구성원, 멤버의 한글·영문 이름, 대표 사진, 위키미디어 공용 분류
    - 위키미디어 공용: 멤버 사진 여러 장과 작성자·라이선스 (출처 표시 필요)
    - Deezer: 개인 페이지가 있는 멤버의 프로필 사진. 키 없음
    - Spotify: 멤버의 프로필 사진. 환경변수 SPOTIFY_CLIENT_ID, SPOTIFY_CLIENT_SECRET 가 있으면 Web API 로
      위키데이터·MusicBrainz 의 Spotify 아티스트 ID 사진(640px)을 받고, ID 가 없으면 이름으로 검색한다(동명이인 주의).
      키가 없으면 ID 가 있는 멤버만 공개 임베드 주소(oEmbed, 320px)로 받는다. 앨범 표지는 버린다
그룹은 #75 Last.fm 응답(임시 폴더 kwave_lastfm_cache)의 MusicBrainz ID 를 먼저 쓰고, 한국 그룹이 아니거나 이름이
맞지 않으면 이름으로 다시 찾는다. 응답은 임시 폴더(kwave_member_cache)에 저장해 다시 실행하면 받은 것은 건너뛴다.
자동으로 고른 사진·멤버는 초안일 뿐이고, 검수 페이지에서 사람이 확인해서 확정한다.
파이썬 표준 라이브러리만 쓴다.
"""

import base64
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

USER_AGENT = "K-Wave-Capstone/0.1 (student project; https://github.com/PKNU-K-Wave)"
CACHE_DIR = os.path.join(tempfile.gettempdir(), "kwave_member_cache")
LASTFM_CACHE_DIR = os.path.join(tempfile.gettempdir(), "kwave_lastfm_cache")
# 호스트별 요청 간격 (MusicBrainz 는 초당 1회까지)
INTERVALS = {"musicbrainz.org": 1.1, "www.wikidata.org": 0.2, "commons.wikimedia.org": 0.2,
             "api.deezer.com": 0.15, "open.spotify.com": 0.3, "api.spotify.com": 0.1}
MAX_ATTEMPTS = 5
COMMONS_CATEGORY_LIMIT = 12
# 인물 분류가 없어도 사진을 찾도록 위키미디어에서 이름으로도 검색한다
COMMONS_SEARCH_LIMIT = 8
THUMB_WIDTH = 500

HANGUL = re.compile("[가-힣]")
LATIN = re.compile("[A-Za-z]")
# 한글·로마자·숫자·흔한 기호만 쓴 이름이 아니면 확인 필요로 표시한다
ODD_SCRIPT = re.compile(r"[^\w\s가-힣A-Za-z0-9.\-'&()·:!?*,/]|[฀-๿؀-ۿЀ-ӿ]")
# 사진 파일 이름에 이런 말이 있으면 단체·행사 사진일 가능성이 커서 뒤로 미룬다
EVENT_WORDS = re.compile(r"기자간담회|간담회|제작발표회|발표회|쇼케이스|시사회|레드카펫|포토월|press|conference|showcase|premiere|"
                         r"red.?carpet|ceremony|시상식|awards?|group|단체", re.I)
CROP_WORDS = re.compile(r"crop|profile|portrait|프로필", re.I)
# 두 사람 이상이 같이 나온 사진, 방송·영상 캡처
MULTI_WORDS = re.compile(r"&| and |＆|와 |과 ")
CAPTURE_WORDS = re.compile(r"\d+m\d+s|screenshot|캡처|캡쳐|\(TV10\)|youtube", re.I)
# 사인·로고 이미지는 사진이 아니라 후보에서 뺀다
NOT_PHOTO_WORDS = re.compile(r"signature|autograph|싸인|사인|서명|logo|로고", re.I)
# Deezer 는 이름만으로 찾아 동명이인이 섞이므로 팬이 이만큼 이상인 페이지만 후보로 넣는다
MIN_EXTERNAL_FANS = 1000

# Spotify 이미지 주소 앞부분: ab676161 은 아티스트 사진, ab67616d 는 앨범 표지
SPOTIFY_ARTIST_IMAGE = re.compile(r"/image/ab676161")
SPOTIFY_ARTIST_URL = re.compile(r"open\.spotify\.com/artist/([A-Za-z0-9]{22})")

_last_request = {}
_spotify_token = None


def main():
    args = sys.argv[1:]
    limit = None
    if "--limit" in args:
        i = args.index("--limit")
        limit = int(args[i + 1])
        args = args[:i] + args[i + 2:]
    if len(args) != 2:
        print(__doc__, file=sys.stderr)
        sys.exit(1)
    data_dir, out_dir = args
    os.makedirs(CACHE_DIR, exist_ok=True)
    os.makedirs(out_dir, exist_ok=True)

    artists = [row for row in read_csv(os.path.join(data_dir, "K-Pop", "k_music_artist.csv"))
               if row["group_or_solo"].strip() != "솔로"]
    if limit is not None:
        artists = artists[:limit]
    print(f"대상 {len(artists)}팀 (Spotify {'Web API' if spotify_enabled() else '키 없음, 공개 임베드 정보만'})",
          file=sys.stderr)

    groups = []
    for index, row in enumerate(artists, 1):
        groups.append(collect_group(row))
        print(f"  {index}/{len(artists)} {row['artist_name']}: 멤버 {len(groups[-1]['members'])}명", file=sys.stderr, flush=True)

    path = os.path.join(out_dir, "member_candidates.json")
    with open(path, "w", encoding="utf-8") as f:
        json.dump({"groups": groups}, f, ensure_ascii=False, indent=1)
    print_summary(groups, path)


# 한 아티스트의 MusicBrainz 그룹을 찾고 멤버와 사진 후보를 모은다
def collect_group(row):
    names = [n for n in dict.fromkeys([row["artist_name_en"].strip(), row["artist_name"].strip()]) if n]
    group = {"artist_id": row["artist_id"], "name": row["artist_name"], "name_en": row["artist_name_en"],
             "group_or_solo": row["group_or_solo"].strip(), "mb_id": None, "mb_name": None, "mb_type": None,
             "wikidata": None, "members": [], "flags": []}
    mb = find_musicbrainz_group(names)
    if mb is None:
        group["flags"].append("MusicBrainz 에서 아티스트를 못 찾음")
        return group
    group.update(mb_id=mb["id"], mb_name=mb["name"], mb_type=mb.get("type"))
    if mb.get("type") == "Person":
        group["flags"].append("MusicBrainz 는 개인(솔로)으로 봄")
        return group

    members = {}
    for rel in mb.get("relations", []):
        if rel["type"] == "member of band" and rel["direction"] == "backward":
            add_mb_member(members, rel)
    group_qid = wikidata_id(mb)
    group["wikidata"] = group_qid
    if group_qid:
        add_wikidata_members(members, group_qid)

    group_names = [n for n in (row["artist_name"], row["artist_name_en"], mb["name"]) if n]
    for member in members.values():
        fill_member(member, group_names)
    merged = merge_same_people(list(members.values()))
    for member in merged:
        others = [n for m in merged if m is not member for n in (m["name_ko"], m["name_en"]) if n and len(norm(n)) >= 2]
        member["pick"] = auto_pick(member["photos"], [row["artist_name"], row["artist_name_en"]], member, others)
    ordered = sorted(merged, key=lambda m: (m["former"], m["begin"] or "9999", m["name"] or ""))
    for order, member in enumerate(ordered, 1):
        member["order"] = order
    group["members"] = ordered
    group["flags"].extend(group_flags(ordered))
    return group


# Last.fm 응답의 MusicBrainz ID → 이름 검색 순으로 한국 그룹을 찾는다. 이름이 맞는 것만 인정
def find_musicbrainz_group(names):
    for mbid in lastfm_mbids(names):
        mb = musicbrainz(f"artist/{mbid}", inc="aliases+artist-rels+url-rels")
        if mb and is_korean_act(mb) and name_matches(mb, names):
            return mb
    for name in names:
        query = f'artist:"{name}" OR alias:"{name}"'
        found = musicbrainz("artist/", query=query, limit=10).get("artists", [])
        for candidate in found:
            if is_korean_act(candidate) and name_matches(candidate, names):
                return musicbrainz(f"artist/{candidate['id']}", inc="aliases+artist-rels+url-rels")
    return None


def lastfm_mbids(names):
    ids = []
    for name in names:
        for autocorrect in (1, 0):
            key = hashlib.sha1(json.dumps({"method": "artist.getinfo", "artist": name, "autocorrect": autocorrect},
                                          sort_keys=True, ensure_ascii=False).encode()).hexdigest()
            path = os.path.join(LASTFM_CACHE_DIR, key + ".json")
            if os.path.exists(path):
                with open(path, encoding="utf-8") as f:
                    mbid = (json.load(f).get("artist") or {}).get("mbid")
                if mbid and mbid not in ids:
                    ids.append(mbid)
    return ids


def is_korean_act(mb):
    area = ((mb.get("area") or {}).get("name") or "")
    return mb.get("country") == "KR" or "Korea" in area or any(
        HANGUL.search(a.get("name", "")) for a in mb.get("aliases") or []) or HANGUL.search(mb.get("name", ""))


def name_matches(mb, names):
    keys = {norm(n) for n in names}
    candidates = [mb.get("name", ""), mb.get("sort-name", "")] + [a.get("name", "") for a in mb.get("aliases") or []]
    return any(norm(c) in keys for c in candidates if c)


def norm(text):
    return re.sub(r"[\W_]+", "", unicodedata.normalize("NFKC", text).lower())


def add_mb_member(members, rel):
    artist = rel["artist"]
    key = "mb:" + artist["id"]
    member = members.setdefault(key, new_member(mb_id=artist["id"], name=artist["name"]))
    member["sources"].add("MusicBrainz")
    # 같은 사람이 여러 번 들어와 있으면(재가입 등) 하나라도 현재 활동이면 현재 멤버로 본다
    ended = bool(rel.get("ended"))
    member["former"] = member["former"] and ended if member["seen"] else ended
    member["seen"] = True
    begin = rel.get("begin")
    if begin and (member["begin"] is None or begin < member["begin"]):
        member["begin"] = begin


def add_wikidata_members(members, group_qid):
    entity = wikidata_entity(group_qid)
    # MusicBrainz 멤버와 같은 사람인지 위키데이터 ID 로 맞추려고 먼저 채운다
    for member in members.values():
        if member["qid"] is None and member["mb_id"]:
            member["qid"] = member_wikidata_id(member["mb_id"])
    by_qid = {m["qid"]: m for m in members.values() if m["qid"]}
    for claim in (entity.get("claims") or {}).get("P527", []):
        value = (claim.get("mainsnak", {}).get("datavalue") or {}).get("value") or {}
        qid = value.get("id")
        if not qid:
            continue
        ended = bool(claim.get("qualifiers", {}).get("P582"))
        member = by_qid.get(qid)
        if member is None:
            member = new_member(qid=qid)
            member["former"] = ended
            members["wd:" + qid] = member
            by_qid[qid] = member
        member["sources"].add("위키데이터")


def new_member(mb_id=None, qid=None, name=None):
    return {"mb_id": mb_id, "qid": qid, "name": name, "name_ko": None, "name_en": None, "former": False,
            "seen": False, "begin": None, "sources": set(), "photos": [], "pick": None, "order": 0}


def member_wikidata_id(mb_id):
    mb = musicbrainz(f"artist/{mb_id}", inc="url-rels+aliases")
    return wikidata_id(mb)


def wikidata_id(mb):
    for rel in (mb or {}).get("relations", []):
        if rel.get("type") == "wikidata":
            return rel["url"]["resource"].rsplit("/", 1)[1]
    return None


# 멤버의 한글·영문 활동명과 사진 후보를 채운다
def fill_member(member, group_names):
    mb = musicbrainz(f"artist/{member['mb_id']}", inc="url-rels+aliases") if member["mb_id"] else {}
    if member["qid"] is None and mb:
        member["qid"] = wikidata_id(mb)
    entity = wikidata_entity(member["qid"]) if member["qid"] else {}
    labels = entity.get("labels") or {}
    pseudonyms = [(c.get("mainsnak", {}).get("datavalue") or {}).get("value") for c in
                  (entity.get("claims") or {}).get("P742", [])]
    aliases = [a for a in (mb or {}).get("aliases") or []]

    ko = [member["name"] if member["name"] and HANGUL.search(member["name"]) else None]
    ko += [a["name"] for a in aliases if a.get("locale") == "ko" and a.get("primary")]
    ko += [a["name"] for a in aliases if HANGUL.search(a.get("name", "")) and a.get("type") != "Legal name"]
    ko += [p for p in pseudonyms if isinstance(p, str) and HANGUL.search(p)]
    ko += [(labels.get("ko") or {}).get("value")]
    en = [member["name"] if member["name"] and LATIN.search(member["name"]) and not HANGUL.search(member["name"]) else None]
    en += [a["name"] for a in aliases if a.get("locale") == "en" and a.get("primary")]
    en += [p for p in pseudonyms if isinstance(p, str) and LATIN.search(p) and not HANGUL.search(p)]
    en += [(labels.get("en") or {}).get("value")]
    member["name_ko"] = next((n for n in ko if n), None)
    member["name_en"] = next((n for n in en if n), None)
    member["name"] = member["name"] or member["name_ko"] or member["name_en"]

    photos = commons_photos(entity, member, group_names)
    photos += spotify_photos(spotify_ids(entity, mb), member)
    photos += external_photos(member, "Deezer", deezer_photo)
    member["photos"] = photos
    member["sources"] = sorted(member["sources"])
    del member["seen"]


# MusicBrainz 와 위키데이터에 따로 잡힌 같은 사람(한글 이름이나 영문 이름이 같음)을 하나로 합친다
def merge_same_people(members):
    merged = []
    for member in members:
        keys = {norm(n) for n in (member["name_ko"], member["name_en"], member["name"]) if n}
        same = next((m for m in merged if keys & {norm(n) for n in (m["name_ko"], m["name_en"], m["name"]) if n}), None)
        if same is None:
            merged.append(member)
            continue
        # MusicBrainz 쪽의 탈퇴 여부·순서를 믿고, 비어 있는 이름·ID·사진은 서로 채운다
        base, other = (same, member) if same["mb_id"] or not member["mb_id"] else (member, same)
        for key in ("mb_id", "qid", "name_ko", "name_en", "begin"):
            base[key] = base[key] or other[key]
        base["sources"] = sorted(set(base["sources"]) | set(other["sources"]))
        urls = {p["url"] for p in base["photos"]}
        base["photos"] += [p for p in other["photos"] if p["url"] not in urls]
        if base is member:
            merged[merged.index(same)] = member
    return merged


# 위키데이터 대표 사진 + 위키미디어 공용 분류의 사진 + 이름 검색 결과 (작성자·라이선스 포함)
def commons_photos(entity, member, group_names):
    claims = entity.get("claims") or {}
    files = []
    for claim in claims.get("P18", []):
        files.append((claim["mainsnak"].get("datavalue") or {}).get("value"))
    category = next(((c["mainsnak"].get("datavalue") or {}).get("value") for c in claims.get("P373", [])), None)
    if category:
        result = commons(list="categorymembers", cmtitle="Category:" + category, cmtype="file",
                         cmlimit=COMMONS_CATEGORY_LIMIT)
        files += [m["title"].split(":", 1)[1] for m in (result.get("query") or {}).get("categorymembers", [])]
    searched = set()
    for query in commons_queries(member, group_names):
        result = commons(list="search", srnamespace=6, srlimit=COMMONS_SEARCH_LIMIT, srsearch=query)
        found = [m["title"].split(":", 1)[1] for m in (result.get("query") or {}).get("search", [])]
        searched.update(f for f in found if f not in files)
        files += found
    files = [f for f in dict.fromkeys(files) if f and not f.lower().endswith((".svg", ".ogg", ".webm", ".pdf"))
             and not NOT_PHOTO_WORDS.search(f)]
    if not files:
        return []
    info = commons(prop="imageinfo", iiprop="url|size|extmetadata", iiurlwidth=THUMB_WIDTH,
                   titles="|".join("File:" + f for f in files[:50]))
    photos = []
    representative = files[0] if claims.get("P18") else None
    for page in ((info.get("query") or {}).get("pages") or {}).values():
        ii = (page.get("imageinfo") or [None])[0]
        if not ii:
            continue
        meta = ii.get("extmetadata") or {}
        name = page["title"].split(":", 1)[1]
        photos.append({
            "source": "위키미디어 공용",
            "url": strip_query(ii.get("thumburl") or ii["url"]),
            "page": ii.get("descriptionurl"),
            "author": strip_html(meta.get("Artist", {}).get("value", "")),
            "license": meta.get("LicenseShortName", {}).get("value", ""),
            "width": ii.get("width"), "height": ii.get("height"),
            "title": name,
            "representative": name == representative,
            # 이름 검색으로만 찾은 사진은 다른 사람일 수 있다
            "searched": name in searched,
        })
    return photos


# 한글 이름은 그대로, 영문 이름은 동명이인이 많아 그룹 이름과 같이 있을 때만 찾는다. 두 글자 미만은 찾지 않는다
def commons_queries(member, group_names):
    queries = []
    if member["name_ko"] and HANGUL.search(member["name_ko"]) and len(norm(member["name_ko"])) >= 2:
        queries.append(f'intitle:"{member["name_ko"]}" filetype:bitmap')
    latin_groups = [g for g in group_names if LATIN.search(g)]
    if member["name_en"] and len(norm(member["name_en"])) >= 2 and latin_groups:
        queries.append(f'intitle:"{member["name_en"]}" "{latin_groups[0]}" filetype:bitmap')
    return queries


def external_photos(member, source, finder):
    for name in [member["name_en"], member["name_ko"]]:
        if name:
            photo = finder(name)
            if photo:
                photo["source"] = source
                return [photo]
    return []


# Deezer 에서 이름이 정확히 같은 아티스트 중 팬이 가장 많은 쪽의 사진 (동명이인일 수 있어 검수 필요)
def deezer_photo(name):
    data = http_json("https://api.deezer.com/search/artist?" + urllib.parse.urlencode({"q": name, "limit": 10}))
    same = [a for a in data.get("data", []) if norm(a.get("name", "")) == norm(name) and a.get("picture_xl")
            and "/artist//" not in a["picture_xl"] and a.get("nb_fan", 0) >= MIN_EXTERNAL_FANS]
    if not same:
        return None
    best = max(same, key=lambda a: a.get("nb_fan", 0))
    return {"url": best["picture_xl"], "page": best.get("link"), "author": "Deezer", "license": "Deezer 제공",
            "width": 1000, "height": 1000, "title": f"{best['name']} (팬 {best.get('nb_fan', 0):,}명)",
            "representative": False}


# 위키데이터(P1902)·MusicBrainz 링크에 적힌 그 사람의 Spotify 아티스트 ID
def spotify_ids(entity, mb):
    ids = [(c.get("mainsnak", {}).get("datavalue") or {}).get("value") for c in
           (entity.get("claims") or {}).get("P1902", [])]
    for rel in (mb or {}).get("relations", []):
        match = SPOTIFY_ARTIST_URL.search((rel.get("url") or {}).get("resource", ""))
        if match:
            ids.append(match.group(1))
    return [i for i in dict.fromkeys(ids) if i]


# Spotify 프로필 사진. 키가 있으면 Web API(ID → 640px, ID 가 없으면 이름 검색), 없으면 공개 임베드 정보(ID 만, 320px)
def spotify_photos(ids, member):
    if spotify_enabled():
        if ids:
            # 여러 명을 한 번에 조회하는 주소(/artists?ids=)는 새 앱에 막혀 있어 한 명씩 조회한다
            artists = [http_json(f"https://api.spotify.com/v1/artists/{i}", auth=spotify_token()) for i in ids]
            return [spotify_photo(a, searched=False) for a in artists if a.get("images")]
        # 새 앱은 팔로워 수를 주지 않아 검색 순서(관련도·인기)에서 이름이 정확히 같은 첫 사람을 쓴다
        for name in (member["name_en"], member["name_ko"]):
            if not name or len(norm(name)) < 2:
                continue
            data = http_json("https://api.spotify.com/v1/search?" + urllib.parse.urlencode(
                {"q": name, "type": "artist", "limit": 10, "market": "KR"}), auth=spotify_token())
            same = [a for a in (data.get("artists") or {}).get("items", []) if norm(a.get("name", "")) == norm(name)
                    and a.get("images")]
            if same:
                return [spotify_photo(same[0], searched=True)]
        return []
    photos = []
    for spotify_id in ids:
        page = f"https://open.spotify.com/artist/{spotify_id}"
        data = http_json("https://open.spotify.com/oembed?" + urllib.parse.urlencode({"url": page}))
        url = data.get("thumbnail_url")
        if url and SPOTIFY_ARTIST_IMAGE.search(url):
            photos.append({"source": "Spotify", "url": url, "page": page, "author": "Spotify", "license": "Spotify 제공",
                           "width": data.get("thumbnail_width"), "height": data.get("thumbnail_height"),
                           "title": data.get("title") or "", "representative": False, "searched": False})
    return photos


def spotify_photo(artist, searched):
    image = artist["images"][0]
    return {"source": "Spotify", "url": image["url"], "page": (artist.get("external_urls") or {}).get("spotify"),
            "author": "Spotify", "license": "Spotify 제공", "width": image.get("width"), "height": image.get("height"),
            "title": artist.get("name", ""), "representative": False, "searched": searched}


def spotify_enabled():
    return bool(os.environ.get("SPOTIFY_CLIENT_ID") and os.environ.get("SPOTIFY_CLIENT_SECRET"))


def spotify_token():
    global _spotify_token
    if _spotify_token is None:
        raw = f"{os.environ['SPOTIFY_CLIENT_ID']}:{os.environ['SPOTIFY_CLIENT_SECRET']}".encode()
        request = urllib.request.Request(
            "https://accounts.spotify.com/api/token", data=b"grant_type=client_credentials",
            headers={"Authorization": "Basic " + base64.b64encode(raw).decode(),
                     "Content-Type": "application/x-www-form-urlencoded"})
        with urllib.request.urlopen(request, timeout=30) as response:
            _spotify_token = json.load(response)["access_token"]
    return _spotify_token


# 1순위 사진: 얼굴 위주로 자른 사진·세로 사진·최근 사진을 높게, 행사·단체 사진을 낮게 본다
def auto_pick(photos, group_names, member, others):
    if not photos:
        return None
    scores = [photo_score(p, group_names, member, others) for p in photos]
    return max(range(len(photos)), key=lambda i: scores[i])


def photo_score(photo, group_names, member, others):
    score = 0.0
    title = photo.get("title") or ""
    if photo["source"] == "위키미디어 공용":
        score += 2 if photo.get("representative") else 0
        score -= 1.5 if photo.get("searched") else 0
        score += 2 if CROP_WORDS.search(title) else 0
        score -= 3 if EVENT_WORDS.search(title) else 0
        score -= 3 if MULTI_WORDS.search(title) else 0
        score -= 5 if CAPTURE_WORDS.search(title) else 0
        # 그룹 이름만 있고 멤버 이름은 없는 사진은 단체 사진일 가능성이 크다
        title_key = norm(title)
        has_group = any(n and norm(n) in title_key for n in group_names)
        has_member = any(n and norm(n) in title_key for n in (member["name_ko"], member["name_en"], member["name"]))
        score -= 2 if has_group and not has_member else 0
        # 같은 그룹 다른 멤버 이름이 같이 있으면 여러 명이 나온 사진이다
        score -= 3 if any(norm(n) in title_key for n in others) else 0
        width, height = photo.get("width") or 1, photo.get("height") or 1
        score += 1 if height >= width else -1
        years = [int(y) for y in re.findall(r"(?<!\d)(20[0-2]\d)(?!\d)", title)]
        score += 1 if years and max(years) >= 2019 else 0
    elif photo["source"] == "Spotify":
        # ID 로 찾은 공식 프로필 사진은 정확하지만 정사각형으로 잘려 있어 위키미디어 대표 사진보다 조금 낮게,
        # 이름으로 검색한 사진은 동명이인일 수 있어 더 낮게 둔다
        score += 0.5 if photo.get("searched") else 1.5
    else:
        # Deezer 는 이름으로 찾아 동명이인일 수 있어 위키미디어 대표 사진보다 낮게 둔다
        score += 0.5
    return score


def group_flags(members):
    flags = []
    if len(members) <= 1:
        flags.append(f"멤버가 {len(members)}명뿐")
    elif all(m["former"] for m in members):
        flags.append("모든 멤버가 탈퇴로 표시됨")
    names = [m["name_ko"] or m["name"] for m in members]
    if len(set(names)) != len(names):
        flags.append("이름이 같은 멤버가 있음")
    if any(ODD_SCRIPT.search(m["name"] or "") for m in members):
        flags.append("한글·영문이 아닌 이름이 있음")
    if any(not m["name_ko"] for m in members):
        flags.append("한글 이름이 없는 멤버가 있음")
    missing = sum(1 for m in members if not m["photos"])
    if missing:
        flags.append(f"사진 후보가 없는 멤버 {missing}명")
    return flags


def musicbrainz(path, **params):
    params["fmt"] = "json"
    return http_json("https://musicbrainz.org/ws/2/" + path + "?" + urllib.parse.urlencode(params))


def wikidata_entity(qid):
    data = http_json(f"https://www.wikidata.org/wiki/Special:EntityData/{qid}.json")
    return (data.get("entities") or {}).get(qid, {})


def commons(**params):
    params.update(action="query", format="json")
    return http_json("https://commons.wikimedia.org/w/api.php?" + urllib.parse.urlencode(params))


# GET 요청을 보내고 JSON 을 돌려준다. 응답은 캐시하고(토큰은 캐시 키에 넣지 않음), 끝내 실패하면 빈 dict
def http_json(url, auth=None):
    path = os.path.join(CACHE_DIR, hashlib.sha1(url.encode()).hexdigest() + ".json")
    if os.path.exists(path):
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    host = urllib.parse.urlparse(url).hostname
    headers = {"User-Agent": USER_AGENT, "Accept": "application/json"}
    if auth:
        headers["Authorization"] = "Bearer " + auth
    body, refreshed = None, False
    for attempt in range(1, MAX_ATTEMPTS + 1):
        wait = INTERVALS.get(host, 0.2) - (time.time() - _last_request.get(host, 0))
        if wait > 0:
            time.sleep(wait)
        _last_request[host] = time.time()
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=60) as response:
                body = json.load(response)
            break
        except urllib.error.HTTPError as e:
            if e.code == 404:
                body = {}
                break
            # Spotify 토큰은 1시간이면 만료되므로 401 이면 한 번 새로 받아 다시 시도한다
            if e.code == 401 and host == "api.spotify.com" and auth and not refreshed:
                global _spotify_token
                _spotify_token, refreshed = None, True
                headers["Authorization"] = "Bearer " + spotify_token()
                continue
            if e.code in (401, 403) and host == "api.spotify.com":
                print("Spotify 키 오류: 환경변수 SPOTIFY_CLIENT_ID, SPOTIFY_CLIENT_SECRET 를 확인하세요.", file=sys.stderr)
                sys.exit(1)
            retry = e.headers.get("Retry-After")
            time.sleep(int(retry) if retry and retry.isdigit() else 3 * attempt)
        except (urllib.error.URLError, TimeoutError, ValueError):
            time.sleep(3 * attempt)
    if body is None:
        print(f"  조회 실패: {url[:120]}", file=sys.stderr)
        return {}
    with open(path, "w", encoding="utf-8") as f:
        json.dump(body, f, ensure_ascii=False)
    return body


def strip_query(url):
    return url.split("?", 1)[0]


def strip_html(text):
    return re.sub(r"\s+", " ", re.sub(r"<[^>]+>", "", text)).strip()


def read_csv(path):
    with open(path, encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


def print_summary(groups, path):
    members = [m for g in groups for m in g["members"]]
    with_photo = sum(1 for m in members if m["photos"])
    persons = sum(1 for g in groups if g["mb_type"] == "Person")
    flagged = sum(1 for g in groups if g["flags"])
    by_source = {}
    for m in members:
        for s in {p["source"] for p in m["photos"]}:
            by_source[s] = by_source.get(s, 0) + 1
    print(f"그룹 {len(groups)}팀 (MusicBrainz 개인 {persons}팀), 멤버 {len(members)}명, "
          f"사진 후보가 있는 멤버 {with_photo}명 {by_source}, 확인 필요 그룹 {flagged}팀 → {path}", file=sys.stderr)


if __name__ == "__main__":
    main()
