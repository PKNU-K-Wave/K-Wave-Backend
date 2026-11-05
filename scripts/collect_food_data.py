"""대표 한식 200종과 조리식품 레시피를 여러 곳에서 모아 K-Food CSV 로 저장한다.

사용법:
    python scripts/collect_food_data.py <K-Wave-Data 폴더>
예시:
    python scripts/collect_food_data.py ../K-Wave-Data            (처음 몇 분, 캐시가 있으면 몇 초)

만드는 파일:
    K-Food/k_food.csv          대표 음식 (FOODS 목록 순서, food_id F001~)
    K-Food/k_recipe.csv        레시피 전체 (대표 음식에 연결되면 food_id)
    K-Food/k_recipe_step.csv   레시피 조리 단계

준비: 아래 키를 환경변수에 넣는다. 키를 코드나 git 에 넣지 않는다.
    DATA_GO_KR_SERVICE_KEY  공공데이터포털 일반 인증키(Decoding). 식품의약품안전처_식품영양성분DB정보 활용신청 필요
    FOODSAFETY_API_KEY      식품안전나라 인증키. 조리식품의 레시피 DB(COOKRCP01) 이용신청 필요
방법:
    - 대표 음식 200종과 분류·매운 정도·식이 조건은 아래 FOODS 에 직접 정해 둔다 (일반적인 조리법 기준).
      영양성분 DB·Wikidata 순위만으로 고르면 밥·고추장 같은 재료나 외국 음식이 섞이고 불고기·막걸리가 빠져서다.
    - 영양성분: 식품영양성분DB정보 품목대표 중 음식 그룹에서 이름(없으면 NUTRITION_NAMES 의 이름)이 같은 행을 쓴다.
      100g(mL)당 값을 식품 중량으로 곱해 1인분 값으로 바꾼다. 중량 단위가 mL 이면 g 으로 본다
    - Wikidata: 한국어 이름(없으면 WIKIDATA_NAMES)으로 찾은 음식 항목의 영·일·중 이름, 위키백과 언어판 수, 대표 사진.
      한식으로 표시된 항목(원산지 한국 또는 한국 요리)만 언어판 수와 사진을 쓴다 (핫도그 → 미국 핫도그 사진 방지)
    - 위키미디어 공용: 대표 사진의 작성자·라이선스 (출처 표시 필요). 사진이 없으면 연결된 레시피 사진(식품의약품안전처)
    - 레시피: COOKRCP01 전체(응용 레시피 포함). 이름 끝이 대표 음식 이름과 같으면 연결한다 ("닭고기김치찌개" → 김치찌개)
    - 로마자 표기는 Wikidata 영어 이름이 한 단어 로마자면 그것, 아니면 국어의 로마자 표기법 기본 규칙으로 만든다
응답은 임시 폴더(kwave_food_cache)에 저장해 다시 실행하면 받은 것은 건너뛴다. 새로 받으려면 그 폴더를 지운다.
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
import urllib.error
import urllib.parse
import urllib.request

USER_AGENT = "K-Wave-Capstone/0.1 (student project; https://github.com/PKNU-K-Wave)"
CACHE_DIR = os.path.join(tempfile.gettempdir(), "kwave_food_cache")
NUTRITION_URL = "https://apis.data.go.kr/1471000/FoodNtrCpntDbInfo03/getFoodNtrCpntDbInq03"
RECIPE_URL = "http://openapi.foodsafetykorea.go.kr/api/{key}/COOKRCP01/json/{start}/{end}"
WIKIDATA_API = "https://www.wikidata.org/w/api.php"
NUTRITION_PAGE_SIZE = 500
RECIPE_PAGE_SIZE = 1000
MAX_ATTEMPTS = 5
THUMB_WIDTH = 640
INTERVALS = {"apis.data.go.kr": 0.3, "openapi.foodsafetykorea.go.kr": 0.5, "www.wikidata.org": 0.2,
             "commons.wikimedia.org": 0.2}

# 대표 음식: 이름|분류|매운 정도(0~3)|식이 표시 (P 돼지고기, B 소고기, S 해산물, V 채식 가능, 빈칸은 닭·오리 등으로 채식 아님)
FOODS = """
비빔밥|RICE|1|B
돌솥비빔밥|RICE|1|B
김밥|RICE|0|P
김치볶음밥|RICE|1|P
제육덮밥|RICE|2|P
오징어덮밥|RICE|2|S
회덮밥|RICE|1|S
알밥|RICE|0|S
삼각김밥|RICE|0|S
누룽지|RICE|0|V
전복죽|RICE|0|S
호박죽|RICE|0|V
팥죽|RICE|0|V
잣죽|RICE|0|V
쌈밥|RICE|1|P
보리밥|RICE|0|V
곤드레밥|RICE|0|V
오곡밥|RICE|0|V
잡채밥|RICE|1|P
콩나물밥|RICE|1|B
물냉면|NOODLE|0|B
비빔냉면|NOODLE|2|B
밀면|NOODLE|1|B
막국수|NOODLE|1|
칼국수|NOODLE|0|S
잔치국수|NOODLE|0|S
비빔국수|NOODLE|2|V
콩국수|NOODLE|0|V
수제비|NOODLE|0|S
라면|NOODLE|2|
짜장면|NOODLE|0|P
짬뽕|NOODLE|2|PS
울면|NOODLE|0|S
만두|NOODLE|0|P
군만두|NOODLE|0|P
물만두|NOODLE|0|P
김치만두|NOODLE|1|P
고기만두|NOODLE|0|P
짜파구리|NOODLE|1|
미역국|SOUP|0|B
삼계탕|SOUP|0|
설렁탕|SOUP|0|B
곰탕|SOUP|0|B
갈비탕|SOUP|0|B
꼬리곰탕|SOUP|0|B
육개장|SOUP|2|B
해장국|SOUP|1|B
된장국|SOUP|0|S
콩나물국|SOUP|0|S
북어국|SOUP|0|S
떡국|SOUP|0|B
떡만두국|SOUP|0|PB
만두국|SOUP|0|PB
순대국|SOUP|1|P
돼지국밥|SOUP|0|P
콩나물국밥|SOUP|1|S
추어탕|SOUP|1|S
연포탕|SOUP|0|S
도가니탕|SOUP|0|B
닭곰탕|SOUP|0|
선짓국|SOUP|1|B
재첩국|SOUP|0|S
닭한마리|SOUP|0|
물회|SOUP|2|S
김치찌개|STEW|2|P
된장찌개|STEW|1|S
순두부찌개|STEW|2|S
부대찌개|STEW|2|P
청국장찌개|STEW|1|B
감자탕|STEW|2|P
동태찌개|STEW|2|S
꽃게탕|STEW|2|S
곱창전골|STEW|2|B
버섯전골|STEW|1|B
닭볶음탕|STEW|2|
불낙전골|STEW|2|BS
콩비지찌개|STEW|1|P
매운탕|STEW|2|S
불고기|GRILL|0|B
삼겹살|GRILL|0|P
갈비구이|GRILL|0|B
돼지갈비구이|GRILL|0|P
떡갈비|GRILL|0|B
닭갈비|GRILL|2|
제육볶음|GRILL|2|P
오징어볶음|GRILL|2|S
낙지볶음|GRILL|3|S
주꾸미볶음|GRILL|3|S
잡채|GRILL|0|B
갈비찜|GRILL|0|B
찜닭|GRILL|1|
아귀찜|GRILL|2|S
보쌈|GRILL|0|P
족발|GRILL|0|P
수육|GRILL|0|P
곱창구이|GRILL|0|B
막창구이|GRILL|0|P
양념치킨|GRILL|1|
프라이드치킨|GRILL|0|
고등어구이|GRILL|0|S
갈치구이|GRILL|0|S
장어구이|GRILL|0|S
더덕구이|GRILL|1|V
두부김치|GRILL|1|P
김치찜|GRILL|1|P
돼지불고기|GRILL|2|P
파전|GRILL|0|V
해물파전|GRILL|0|S
김치전|GRILL|1|S
녹두전|GRILL|0|P
감자전|GRILL|0|V
부추전|GRILL|0|V
육전|GRILL|0|B
탕수육|GRILL|0|P
깐풍기|GRILL|2|
달걀찜|GRILL|0|V
달걀말이|GRILL|0|V
육회|GRILL|0|B
김치|SIDE|2|S
깍두기|SIDE|2|S
오이소박이|SIDE|2|S
물김치|SIDE|0|V
동치미|SIDE|0|V
나박김치|SIDE|0|V
열무김치|SIDE|1|S
파김치|SIDE|2|S
겉절이|SIDE|2|S
간장게장|SIDE|0|S
양념게장|SIDE|3|S
명란젓|SIDE|1|S
멸치볶음|SIDE|0|S
콩나물무침|SIDE|0|V
시금치나물|SIDE|0|V
고사리나물|SIDE|0|V
도라지생채|SIDE|2|V
무생채|SIDE|1|V
오이무침|SIDE|1|V
장조림|SIDE|0|B
두부조림|SIDE|1|V
감자조림|SIDE|0|V
어묵볶음|SIDE|0|S
미역줄기볶음|SIDE|0|V
도토리묵무침|SIDE|1|V
탕평채|SIDE|0|B
골뱅이무침|SIDE|2|S
오징어채볶음|SIDE|1|S
떡볶이|STREET|2|S
라볶이|STREET|2|S
순대|STREET|0|P
어묵탕|STREET|0|S
김말이튀김|STREET|0|V
호떡|STREET|0|V
붕어빵|STREET|0|V
계란빵|STREET|0|V
닭강정|STREET|1|
닭꼬치|STREET|1|
소떡소떡|STREET|1|P
핫도그|STREET|0|P
떡꼬치|STREET|1|V
순대볶음|STREET|2|P
길거리 토스트|STREET|0|P
회오리감자|STREET|0|V
번데기|STREET|0|
쫄면|STREET|2|V
송편|RICE_CAKE|0|V
인절미|RICE_CAKE|0|V
가래떡|RICE_CAKE|0|V
백설기|RICE_CAKE|0|V
시루떡|RICE_CAKE|0|V
찹쌀떡|RICE_CAKE|0|V
꿀떡|RICE_CAKE|0|V
절편|RICE_CAKE|0|V
경단|RICE_CAKE|0|V
무지개떡|RICE_CAKE|0|V
증편|RICE_CAKE|0|V
쑥떡|RICE_CAKE|0|V
화전|RICE_CAKE|0|V
약과|DESSERT|0|V
유과|DESSERT|0|V
약식|DESSERT|0|V
다식|DESSERT|0|V
매작과|DESSERT|0|V
팥빙수|DESSERT|0|V
호두과자|DESSERT|0|V
황남빵|DESSERT|0|V
꽈배기|DESSERT|0|V
달고나|DESSERT|0|V
곶감|DESSERT|0|V
식혜|DRINK|0|V
수정과|DRINK|0|V
소주|DRINK|0|V
막걸리|DRINK|0|V
미숫가루|DRINK|0|V
유자차|DRINK|0|V
옥수수차|DRINK|0|V
대추차|DRINK|0|V
오미자차|DRINK|0|V
생강차|DRINK|0|V
수박화채|DRINK|0|V
보리차|DRINK|0|V
"""

# 영양성분 DB 에서 이름이 다른 음식 (대표 음식 이름 → DB 이름)
NUTRITION_NAMES = {
    "삼겹살": "삼겹살구이", "불고기": "소불고기", "프라이드치킨": "닭튀김", "찜닭": "닭찜", "김치": "배추김치",
    "콩나물국밥": "콩나물국밥", "선짓국": "선지해장국", "재첩국": "재첩국", "청국장찌개": "청국장찌개",
    "콩비지찌개": "콩비지찌개", "녹두전": "녹두빈대떡", "달걀찜": "달걀찜", "곶감": "곶감",
}
# Wikidata 에서 다른 이름으로 찾는 음식
WIKIDATA_NAMES = {"프라이드치킨": "한국식 치킨", "찜닭": "안동찜닭", "녹두전": "빈대떡", "핫도그": "한국식 핫도그"}
# 레시피 연결에 함께 쓰는 별칭 (레시피 이름 끝이 이 말이면 그 음식)
RECIPE_ALIASES = {"달걀찜": ["계란찜"], "달걀말이": ["계란말이"], "만두국": ["만둣국"], "북어국": ["북엇국"],
                  "김치": ["배추김치"], "찜닭": ["닭찜"], "녹두전": ["빈대떡"], "프라이드치킨": ["후라이드치킨"]}
# 이름 끝은 같지만 다른 음식인 레시피 ("양파김치" 는 파김치가 아님)
RECIPE_NOT = {"파김치": ["양파김치"]}

CATEGORIES = ("RICE", "NOODLE", "SOUP", "STEW", "GRILL", "SIDE", "STREET", "RICE_CAKE", "DESSERT", "DRINK")
# 영양성분 DB 의 AMT_NUM 번호 (100g 또는 100mL 당)
NUTRIENTS = {"calories_kcal": "AMT_NUM1", "carbohydrate_g": "AMT_NUM6", "protein_g": "AMT_NUM3",
             "fat_g": "AMT_NUM4", "sodium_mg": "AMT_NUM13"}
KOREA = {"Q884", "Q18097", "Q423"}
KOREAN_CUISINE = "Q647500"
FOOD_CLASSES = {"Q2095", "Q746549", "Q40050", "Q154", "Q1778821", "Q19861951"}
FOOD_DESCRIPTION = re.compile(r"요리|음식|반찬|국물|찌개|떡|과자|음료|술|차|dish|food|cuisine|soup|stew|noodle|rice|"
                              r"drink|beverage|dessert|cake|bread|snack|pancake|porridge|kimchi|liquor|tea", re.I)
WIKIPEDIA_SITE = re.compile(r"^[a-z_]+wiki$")
NON_WIKIPEDIA_SITES = {"commonswiki", "specieswiki", "metawiki", "mediawikiwiki", "wikidatawiki", "sourceswiki",
                       "incubatorwiki", "outreachwiki", "wikimaniawiki", "foundationwiki"}
LATIN_WORD = re.compile(r"^[A-Za-z][A-Za-z\-']*$")
# 레시피 단계 끝에 붙은 사진 표시 글자 ("건진다.a"), 앞의 번호 ("1. ")
STEP_MARK = re.compile(r"(?<=[.!?])\s*[a-z]$")
STEP_NUMBER = re.compile(r"^\s*\d+\s*[.)]\s*")

FOOD_HEADER = ["food_id", "name", "name_romanized", "name_en", "name_ja", "name_zh", "category_code", "spice_level",
               "is_vegetarian", "contains_pork", "contains_beef", "contains_seafood", "serving_size_g", "calories_kcal",
               "carbohydrate_g", "protein_g", "fat_g", "sodium_mg", "image_url", "image_author", "image_license",
               "image_source_url", "wikidata_id", "wikipedia_languages", "nutrition_food_code"]
RECIPE_HEADER = ["recipe_id", "food_id", "name", "dish_type", "cooking_method", "ingredients", "tip", "hash_tag",
                 "serving_size_g", "calories_kcal", "carbohydrate_g", "protein_g", "fat_g", "sodium_mg", "image_url"]
STEP_HEADER = ["recipe_id", "step_order", "description", "image_url"]

_last_request = {}


def main():
    if len(sys.argv) != 2:
        print(__doc__, file=sys.stderr)
        sys.exit(1)
    data_dir = sys.argv[1]
    keys = {name: os.environ.get(name, "").strip() for name in ("DATA_GO_KR_SERVICE_KEY", "FOODSAFETY_API_KEY")}
    missing = [name for name, value in keys.items() if not value]
    if missing:
        print(f"환경변수가 없습니다: {', '.join(missing)}", file=sys.stderr)
        sys.exit(1)
    os.makedirs(CACHE_DIR, exist_ok=True)
    out_dir = os.path.join(data_dir, "K-Food")
    os.makedirs(out_dir, exist_ok=True)

    foods = parse_foods()
    print("영양성분 DB 받는 중", file=sys.stderr, flush=True)
    add_nutrition(foods, fetch_nutrition_rows(keys["DATA_GO_KR_SERVICE_KEY"]))
    print("Wikidata 찾는 중", file=sys.stderr, flush=True)
    add_wikidata(foods)
    print("레시피 DB 받는 중", file=sys.stderr, flush=True)
    recipes = [recipe_from_row(row) for row in fetch_recipe_rows(keys["FOODSAFETY_API_KEY"])]
    link_recipes(foods, recipes)
    for food in foods:
        choose_image(food, recipes)
        food["name_romanized"] = romanized(food)

    write_csv(os.path.join(out_dir, "k_food.csv"), FOOD_HEADER, [food_row(f) for f in foods])
    write_csv(os.path.join(out_dir, "k_recipe.csv"), RECIPE_HEADER, [recipe_row(r) for r in recipes])
    write_csv(os.path.join(out_dir, "k_recipe_step.csv"), STEP_HEADER,
              [[r["recipe_id"], s["order"], s["description"], s["image_url"]] for r in recipes for s in r["steps"]])
    print_summary(foods, recipes, out_dir)


def parse_foods():
    foods = []
    for line in FOODS.strip().splitlines():
        name, category, spice, diet = line.split("|")
        if category not in CATEGORIES:
            raise ValueError(f"모르는 분류: {line}")
        foods.append({"food_id": f"F{len(foods) + 1:03d}", "name": name, "category_code": category,
                      "spice_level": int(spice), "pork": "P" in diet, "beef": "B" in diet, "seafood": "S" in diet,
                      "vegetarian": "V" in diet, "nutrition": None, "wikidata": None, "image": None})
    names = [f["name"] for f in foods]
    if len(set(names)) != len(names):
        raise ValueError("FOODS 에 같은 이름이 두 번 있습니다")
    return foods


# ---------------------------------------------------------------------------------------------------------------
# 영양성분 DB

def fetch_nutrition_rows(key):
    rows, page = [], 1
    while True:
        body = http_json(NUTRITION_URL, {"serviceKey": key, "type": "json", "pageNo": page,
                                         "numOfRows": NUTRITION_PAGE_SIZE, "DB_CLASS_NM": "품목대표"},
                         secret_params=("serviceKey",)).get("body") or {}
        rows += body.get("items") or []
        if page * NUTRITION_PAGE_SIZE >= int(body.get("totalCount") or 0) or not body.get("items"):
            return [r for r in rows if r.get("DB_GRP_NM") == "음식"]
        page += 1


# 이름이 같은 행을 찾는다 (식품명 → 대표 식품명 순). 여러 행이면 중량이 g 단위이고 최근 수정한 행
def add_nutrition(foods, rows):
    by_name, by_ref = {}, {}
    for row in rows:
        by_name.setdefault(norm(row["FOOD_NM_KR"]), []).append(row)
        by_ref.setdefault(norm(row.get("FOOD_REF_NM")), []).append(row)
    for food in foods:
        target = norm(NUTRITION_NAMES.get(food["name"], food["name"]))
        group = by_name.get(target) or [r for r in by_ref.get(target, []) if norm(r["FOOD_NM_KR"]) == target] \
            or by_ref.get(target)
        if group:
            best = sorted(group, key=lambda r: (not (r.get("Z10500") or "").endswith("g"),
                                                -int(re.sub(r"\D", "", r.get("UPDATE_DATE") or "") or 0)))[0]
            food["nutrition"] = serving_nutrition(best)


def serving_nutrition(row):
    match = re.match(r"([\d.,]+)\s*(g|mL)", row.get("Z10500") or "")
    weight = number(match.group(1)) if match else None
    values = {"food_code": row.get("FOOD_CD"), "serving_size_g": round(weight) if weight else None}
    for name, field in NUTRIENTS.items():
        value = number(row.get(field))
        values[name] = None if value is None or weight is None else round(value * weight / 100, 1)
    return values


# ---------------------------------------------------------------------------------------------------------------
# Wikidata · 위키미디어 공용

def add_wikidata(foods):
    hits = {}
    for food in foods:
        name = WIKIDATA_NAMES.get(food["name"], food["name"])
        data = http_json(WIKIDATA_API, {"action": "wbsearchentities", "search": name, "language": "ko",
                                        "uselang": "ko", "type": "item", "limit": 7, "format": "json"})
        hits[food["food_id"]] = [r["id"] for r in data.get("search", [])
                                 if norm(name) in (norm(r.get("label")), norm((r.get("match") or {}).get("text")))]
    entities = fetch_entities(sorted({q for ids in hits.values() for q in ids}))
    for food in foods:
        matches = [dish_from_entity(entities[q]) for q in hits[food["food_id"]] if q in entities and is_food(entities[q])]
        # 한식으로 표시된 항목을 먼저, 그다음 위키백과 언어판이 많은 항목
        matches.sort(key=lambda d: (not d["korean"], -d["sites"]))
        food["wikidata"] = matches[0] if matches else None
    add_image_credits([f["wikidata"] for f in foods if f["wikidata"] and f["wikidata"]["korean"]])


def fetch_entities(qids):
    entities = {}
    for i in range(0, len(qids), 50):
        data = http_json(WIKIDATA_API, {"action": "wbgetentities", "ids": "|".join(qids[i:i + 50]), "format": "json",
                                        "props": "labels|descriptions|sitelinks|claims",
                                        "languages": "ko|en|ja|zh|zh-hans"})
        entities.update(data.get("entities") or {})
    return entities


def claim_ids(entity, prop):
    return {((c.get("mainsnak") or {}).get("datavalue") or {}).get("value", {}).get("id")
            for c in (entity.get("claims") or {}).get(prop, []) if isinstance(
                ((c.get("mainsnak") or {}).get("datavalue") or {}).get("value"), dict)} - {None}


def is_food(entity):
    if "Q4167410" in claim_ids(entity, "P31"):
        return False
    descriptions = " ".join(d.get("value", "") for d in (entity.get("descriptions") or {}).values())
    return bool(claim_ids(entity, "P2012") or claim_ids(entity, "P186") or FOOD_CLASSES & claim_ids(entity, "P31")
                or FOOD_DESCRIPTION.search(descriptions))


def dish_from_entity(entity):
    label = lambda lang: ((entity.get("labels") or {}).get(lang) or {}).get("value")
    images = sorted(c["mainsnak"]["datavalue"]["value"] for c in (entity.get("claims") or {}).get("P18", [])
                    if (c.get("mainsnak") or {}).get("datavalue"))
    return {
        "qid": entity["id"],
        "korean": bool(claim_ids(entity, "P495") & KOREA) or KOREAN_CUISINE in claim_ids(entity, "P2012"),
        "sites": sum(1 for site in (entity.get("sitelinks") or {})
                     if WIKIPEDIA_SITE.match(site) and site not in NON_WIKIPEDIA_SITES),
        "labels": {"en": label("en"), "ja": label("ja"), "zh": label("zh-hans") or label("zh")},
        "image_file": images[0] if images else None, "image": None,
    }


# 대표 사진의 작성자·라이선스·썸네일을 위키미디어 공용에서 50장씩 받는다
def add_image_credits(dishes):
    files = sorted({d["image_file"] for d in dishes if d["image_file"]})
    info = {}
    for i in range(0, len(files), 50):
        data = http_json("https://commons.wikimedia.org/w/api.php", {
            "action": "query", "format": "json", "prop": "imageinfo", "iiprop": "url|extmetadata",
            "iiurlwidth": THUMB_WIDTH, "titles": "|".join("File:" + f for f in files[i:i + 50])})
        query = data.get("query") or {}
        normalized = {n["to"]: n["from"] for n in query.get("normalized", [])}
        for page in (query.get("pages") or {}).values():
            if not page.get("imageinfo"):
                continue
            ii = page["imageinfo"][0]
            meta = ii.get("extmetadata") or {}
            info[normalized.get(page["title"], page["title"]).removeprefix("File:")] = {
                "url": ii.get("thumburl") or ii.get("url"), "source_url": ii.get("descriptionurl"),
                "author": strip_html((meta.get("Artist") or {}).get("value", "")),
                "license": (meta.get("LicenseShortName") or {}).get("value")}
    for dish in dishes:
        dish["image"] = info.get(dish["image_file"])


# ---------------------------------------------------------------------------------------------------------------
# 레시피 DB

def fetch_recipe_rows(key):
    rows, start = [], 1
    while True:
        url = RECIPE_URL.format(key=urllib.parse.quote(key), start=start, end=start + RECIPE_PAGE_SIZE - 1)
        body = http_json(url, secret_text=key).get("COOKRCP01") or {}
        code = (body.get("RESULT") or {}).get("CODE")
        if code and code not in ("INFO-000", "INFO-200"):
            print(f"레시피 DB 오류: {body['RESULT']}", file=sys.stderr)
            sys.exit(1)
        rows += body.get("row") or []
        if start + RECIPE_PAGE_SIZE - 1 >= int(body.get("total_count") or 0):
            return rows
        start += RECIPE_PAGE_SIZE


def recipe_from_row(row):
    name = row["RCP_NM"].strip()
    lines = [line.strip() for line in (row.get("RCP_PARTS_DTLS") or "").splitlines() if line.strip()]
    if lines and norm(lines[0]) == norm(name):
        lines = lines[1:]
    steps = []
    for i in range(1, 21):
        text = STEP_MARK.sub("", STEP_NUMBER.sub("", (row.get(f"MANUAL{i:02d}") or "").strip())).strip()
        if text:
            steps.append({"order": len(steps) + 1, "description": text,
                          "image_url": https(row.get(f"MANUAL_IMG{i:02d}"))})
    return {
        "recipe_id": row["RCP_SEQ"], "food_id": None, "name": name, "dish_type": row.get("RCP_PAT2"),
        "cooking_method": row.get("RCP_WAY2"), "ingredients": "\n".join(lines),
        "tip": (row.get("RCP_NA_TIP") or "").strip(), "hash_tag": (row.get("HASH_TAG") or "").strip(),
        "serving_size_g": number(row.get("INFO_WGT")), "calories_kcal": number(row.get("INFO_ENG")),
        "carbohydrate_g": number(row.get("INFO_CAR")), "protein_g": number(row.get("INFO_PRO")),
        "fat_g": number(row.get("INFO_FAT")), "sodium_mg": number(row.get("INFO_NA")),
        "image_url": https(row.get("ATT_FILE_NO_MAIN")) or https(row.get("ATT_FILE_NO_MK")), "steps": steps,
    }


# 레시피 이름 끝이 대표 음식 이름(또는 별칭)과 같으면 연결한다. 여러 개면 가장 긴 이름 ("김치찌개" 가 "찌개" 보다 먼저)
def link_recipes(foods, recipes):
    names = [(norm(n), f) for f in foods for n in [f["name"], *RECIPE_ALIASES.get(f["name"], [])]]
    names.sort(key=lambda item: -len(item[0]))
    for recipe in recipes:
        target = norm(recipe["name"])
        recipe["food_id"] = next((f["food_id"] for n, f in names if target.endswith(n)
                                  and not any(target.endswith(x) for x in RECIPE_NOT.get(f["name"], []))), None)


# ---------------------------------------------------------------------------------------------------------------
# 사진 · 로마자 표기

# 한식으로 표시된 Wikidata 항목의 사진, 없으면 연결된 레시피 중 이름이 가장 짧은(기본에 가까운) 레시피 사진
def choose_image(food, recipes):
    wd = food["wikidata"]
    if wd and wd["korean"] and wd["image"]:
        food["image"] = wd["image"]
        return
    linked = sorted((r for r in recipes if r["food_id"] == food["food_id"] and r["image_url"]),
                    key=lambda r: len(r["name"]))
    if linked:
        food["image"] = {"url": linked[0]["image_url"], "author": "식품의약품안전처", "license": "공공누리 제1유형",
                         "source_url": "https://www.foodsafetykorea.go.kr"}


INITIALS = ["g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h"]
MEDIALS = ["a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu",
           "eu", "ui", "i"]
FINALS = ["", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l", "l", "l", "p", "l", "m", "p", "p", "t", "t",
          "ng", "t", "t", "k", "t", "p", "t"]


def romanized(food):
    wd = food["wikidata"]
    en = (wd or {}).get("labels", {}).get("en") or ""
    if wd and wd["korean"] and LATIN_WORD.match(en):
        return en[:1].upper() + en[1:]
    out = []
    for ch in food["name"]:
        code = ord(ch) - 0xAC00
        out.append(INITIALS[code // 588] + MEDIALS[(code % 588) // 28] + FINALS[code % 28] if 0 <= code < 11172 else ch)
    word = "".join(out)
    return word[:1].upper() + word[1:]


# ---------------------------------------------------------------------------------------------------------------
# CSV · 공통

def food_row(food):
    n, wd, image = food["nutrition"] or {}, food["wikidata"] or {}, food["image"] or {}
    labels = wd.get("labels") or {}
    yn = lambda v: "Y" if v else "N"
    return [food["food_id"], food["name"], food["name_romanized"], labels.get("en"), labels.get("ja"), labels.get("zh"),
            food["category_code"], food["spice_level"], yn(food["vegetarian"]), yn(food["pork"]), yn(food["beef"]),
            yn(food["seafood"]), n.get("serving_size_g"), n.get("calories_kcal"), n.get("carbohydrate_g"),
            n.get("protein_g"), n.get("fat_g"), n.get("sodium_mg"), image.get("url"), image.get("author"),
            image.get("license"), image.get("source_url"), wd.get("qid"), wd.get("sites") if wd.get("korean") else 0,
            n.get("food_code")]


def recipe_row(r):
    return [r["recipe_id"], r["food_id"], r["name"], r["dish_type"], r["cooking_method"], r["ingredients"], r["tip"],
            r["hash_tag"], r["serving_size_g"], r["calories_kcal"], r["carbohydrate_g"], r["protein_g"], r["fat_g"],
            r["sodium_mg"], r["image_url"]]


def write_csv(path, header, rows):
    with open(path, "w", encoding="utf-8-sig", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(header)
        writer.writerows([["" if v is None else v for v in row] for row in rows])


# GET 요청을 보내고 JSON 을 돌려준다. 응답은 캐시하고(키는 캐시 키에 넣지 않음), 끝내 실패하면 빈 dict
def http_json(url, params=None, secret_params=(), secret_text=None):
    full = url + ("?" + urllib.parse.urlencode(params) if params else "")
    cache_key = url.replace(urllib.parse.quote(secret_text), "KEY") if secret_text else url
    cache_key += "?" + urllib.parse.urlencode({k: v for k, v in (params or {}).items() if k not in secret_params})
    path = os.path.join(CACHE_DIR, hashlib.sha1(cache_key.encode()).hexdigest() + ".json")
    if os.path.exists(path):
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    host = urllib.parse.urlparse(url).hostname
    body = None
    for attempt in range(1, MAX_ATTEMPTS + 1):
        wait = INTERVALS.get(host, 0.3) - (time.time() - _last_request.get(host, 0))
        if wait > 0:
            time.sleep(wait)
        _last_request[host] = time.time()
        try:
            request = urllib.request.Request(full, headers={"User-Agent": USER_AGENT, "Accept": "application/json"})
            with urllib.request.urlopen(request, timeout=120) as response:
                body = json.loads(response.read().decode("utf-8"))
            break
        except urllib.error.HTTPError as e:
            if e.code in (401, 403):
                print(f"인증 오류({e.code}): {host} 키와 활용신청 상태를 확인하세요.", file=sys.stderr)
                sys.exit(1)
            time.sleep(3 * attempt)
        except (urllib.error.URLError, TimeoutError, ValueError):
            time.sleep(3 * attempt)
    if body is None:
        print(f"  조회 실패: {cache_key[:120]}", file=sys.stderr)
        return {}
    with open(path, "w", encoding="utf-8") as f:
        json.dump(body, f, ensure_ascii=False)
    return body


def norm(text):
    return re.sub(r"[\s()\[\]·,_\-]", "", text or "")


def number(value):
    try:
        return float(str(value).replace(",", "")) if str(value or "").strip() else None
    except ValueError:
        return None


def https(url):
    url = (url or "").strip()
    return "https://" + url[len("http://"):] if url.startswith("http://") else url or None


def strip_html(text):
    return re.sub(r"\s+", " ", re.sub(r"<[^>]+>", "", text)).strip()


def print_summary(foods, recipes, out_dir):
    count = lambda items, test: sum(1 for x in items if test(x))
    print("\n".join([
        f"대표 음식 {len(foods)}종: 영양성분 {count(foods, lambda f: f['nutrition'])}, "
        f"Wikidata {count(foods, lambda f: f['wikidata'])} (한식 표시 {count(foods, lambda f: (f['wikidata'] or {}).get('korean'))}), "
        f"영어 이름 {count(foods, lambda f: ((f['wikidata'] or {}).get('labels') or {}).get('en'))}, "
        f"사진 {count(foods, lambda f: f['image'])}",
        f"레시피 {len(recipes)}건 중 대표 음식에 연결 {count(recipes, lambda r: r['food_id'])}건, "
        f"레시피가 1건 이상인 음식 {len({r['food_id'] for r in recipes if r['food_id']})}종",
        f"영양성분 없음: {', '.join(f['name'] for f in foods if not f['nutrition'])}",
        f"저장: {out_dir}",
    ]), file=sys.stderr)


if __name__ == "__main__":
    main()
