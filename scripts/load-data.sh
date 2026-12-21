#!/usr/bin/env bash
# K-Wave-Data CSV 를 백엔드 import API 로 순서대로 적재한다.
#
# 사용법: bash scripts/load-data.sh <K-Wave-Data 폴더 경로> [백엔드 주소]
# 예시:   bash scripts/load-data.sh ~/IdeaProjects/K-Wave-Data
#         bash scripts/load-data.sh ~/IdeaProjects/K-Wave-Data http://localhost:8080
#
# 준비: 백엔드가 떠 있어야 하고(DB 는 docker compose up -d), 이미 있는 데이터는 건너뛰므로 다시 실행해도 안전하다.
# 주의: 경로는 백엔드를 실행하는 PC 기준이다. 백엔드와 같은 PC 에서 실행한다.

set -euo pipefail

DATA_DIR="${1:-}"
BASE_URL="${2:-http://localhost:8080}"
MAX_SECONDS=3600

if [[ -z "$DATA_DIR" ]]; then
  echo "사용법: bash scripts/load-data.sh <K-Wave-Data 폴더 경로> [백엔드 주소]" >&2
  exit 1
fi
if [[ ! -d "$DATA_DIR" ]]; then
  echo "폴더가 없습니다: $DATA_DIR" >&2
  exit 1
fi
DATA_DIR="$(cd "$DATA_DIR" && pwd)"

# 백엔드가 응답하는지 확인한다
check_backend() {
  if ! curl -s -o /dev/null --max-time 5 "$BASE_URL/api/v1/videos?size=1"; then
    echo "백엔드에 연결할 수 없습니다: $BASE_URL" >&2
    echo "  docker compose up -d 후 백엔드를 먼저 실행하세요." >&2
    exit 1
  fi
}

# UTF-8 바이트 그대로 퍼센트 인코딩한다 (curl --data-urlencode 는 Windows 에서 콘솔 코드페이지로
# 재인코딩해버려 한글 등 비 ASCII 경로가 깨진다 - https://github.com 이슈 다수, 여기서는 직접 구현해 우회한다)
urlencode() {
  local string="$1" strlen=${#1} encoded="" pos c o
  for (( pos=0; pos<strlen; pos++ )); do
    c=${string:$pos:1}
    case "$c" in
      [-_.~a-zA-Z0-9] ) o="${c}" ;;
      * ) printf -v o '%%%02X' "'$c" ;;
    esac
    encoded+="${o}"
  done
  printf '%s' "${encoded}"
}

# CSV 한 개를 import API 로 적재하고 결과를 출력한다
import_csv() {
  local label="$1" endpoint="$2" csv="$3"
  local file="$DATA_DIR/$csv"
  if [[ ! -f "$file" ]]; then
    echo "[$label] CSV 가 없습니다: $file" >&2
    exit 1
  fi
  echo "[$label] $endpoint  ($csv)"
  # Git Bash 의 /c/... 경로는 백엔드(Java) 가 못 읽으므로 Windows 경로(C:\...)로 바꾼다
  local winfile="$file"
  if command -v cygpath >/dev/null 2>&1; then
    winfile="$(cygpath -w "$file")"
  fi
  local response
  response="$(curl -s --max-time "$MAX_SECONDS" -X POST "$BASE_URL/api/v1/import/$endpoint" \
    --data "path=$(urlencode "$winfile")")" || { echo "  요청 실패" >&2; exit 1; }
  report_result "$response"
}

# 아직 모든 사람에게 있지 않은 CSV(번역 등)는 없으면 건너뛰고, 있으면 적재한다
import_csv_if_exists() {
  local label="$1" endpoint="$2" csv="$3"
  if [[ ! -f "$DATA_DIR/$csv" ]]; then
    echo "[$label] CSV 가 없어 건너뜁니다: $csv"
    return 0
  fi
  import_csv "$label" "$endpoint" "$csv"
}

# 응답이 성공이 아니면 내용을 보여 주고 중단한다
report_result() {
  local response="$1"
  if [[ "$response" != *'"success":true'* ]]; then
    echo "  실패: $response" >&2
    exit 1
  fi
  echo "  $response" | sed -E 's/.*"data":(\{[^}]*\}).*/  \1/'
}

check_backend
echo "데이터 폴더: $DATA_DIR"
echo "백엔드: $BASE_URL"
echo

import_csv "1/36 아티스트"       artists/base    K-Pop/k_music_artist.csv
import_csv "2/36 OST 아티스트"   artists/base    K-Pop/k_ost_artist.csv
import_csv "3/36 영상"           videos/base     K-Video/k_video_base.csv
import_csv "4/36 출연 순서·감독 ID"      videos/cast-order K-Video/k_video_base.csv
import_csv "5/36 곡 (수 분 소요)"  songs/base      K-Pop/k_music_final.csv
import_csv "6/36 문화 배경"      videos/background K-Video/k_video_background.csv
import_csv_if_exists "7/36 명대사" videos/famous-lines K-Video/k_video_famous_line.csv
import_csv "8/36 OST"            osts            K-Pop/k_ost.csv
import_csv "9/36 곡 장르·분위기"  songs/genre     K-Pop/k_music_genre.csv
import_csv_if_exists "10/36 작품 번역(en/zh/ja)" videos/translations K-Video/k_video_translation.csv
import_csv_if_exists "11/36 문화 배경 번역(en/zh/ja)" videos/background-translations K-Video/k_video_background_translation.csv
import_csv_if_exists "12/36 명대사 번역(en/zh/ja)" videos/famous-line-translations K-Video/k_video_famous_line_translation.csv
import_csv_if_exists "13/36 배우 이름 번역(en/zh/ja)" videos/actor-translations K-Video/k_actor_name_translation.csv
import_csv_if_exists "14/36 감독 이름 번역(en/zh/ja)" videos/director-translations K-Video/k_director_name_translation.csv
import_csv_if_exists "15/36 배역 이름 영문 표기" videos/character-translations K-Video/k_character_name_translation.csv
import_csv_if_exists "16/36 곡 제목 번역(en/zh/ja)" songs/translations K-Pop/k_song_translation.csv
import_csv_if_exists "17/36 아티스트 이름 번역(en/zh/ja)" artists/translations K-Pop/k_artist_name_translation.csv
import_csv_if_exists "18/36 아티스트 소개·팬덤 번역(en/zh/ja)" artists/description-translations K-Pop/k_artist_translation.csv
import_csv_if_exists "19/36 곡 인기 지표(Last.fm)" songs/popularity K-Pop/k_song_popularity.csv
import_csv_if_exists "20/36 아티스트 인기 지표(Last.fm)" artists/popularity K-Pop/k_artist_popularity.csv
import_csv_if_exists "21/36 그룹 멤버·사진" artists/members K-Pop/k_music_member.csv

import_csv_if_exists "22/36 대표 음식" foods K-Food/k_food.csv
import_csv_if_exists "23/36 음식 이름·소개(ko/en/zh/ja)" foods/translations K-Food/k_food_translation.csv
import_csv_if_exists "24/36 레시피" recipes K-Food/k_recipe.csv
import_csv_if_exists "25/36 레시피 조리 단계" recipes/steps K-Food/k_recipe_step.csv
import_csv_if_exists "26/36 레시피 이름·재료·팁 번역(en/ja/zh)" recipes/translations K-Food/k_recipe_translation.csv
import_csv_if_exists "27/36 조리 단계 번역(en/ja/zh)" recipes/steps/translations K-Food/k_recipe_step_translation.csv

# 작품 속 음식 장면: 영상·음식 적재 이후 (영상 → 음식 FOOD_IN 연결 + 장면 설명·번역)
import_csv_if_exists "28/36 작품 속 음식 장면" relations/food-in K-Video/k_video_food.csv
import_csv_if_exists "29/36 작품 속 음식 장면 번역(en/ja/zh)" relations/food-in/translations K-Video/k_video_food_translation.csv

import_csv_if_exists "30/36 유행 아이템" trends/items K-Trend/k_trend_item.csv
import_csv_if_exists "31/36 유행 아이템 번역(en/ja/zh)" trends/items/translations K-Trend/k_trend_item_translation.csv

echo "[32/36 유행 아이템 검색 추이(네이버 데이터랩, 서버에 키 없으면 건너뜀)] trends/items/refresh"
report_result "$(curl -s --max-time "$MAX_SECONDS" -X POST "$BASE_URL/api/v1/import/trends/items/refresh")"

echo "[33/36 CO_STAR 관계] relations/co-star"
report_result "$(curl -s --max-time "$MAX_SECONDS" -X POST "$BASE_URL/api/v1/import/relations/co-star")"

# 비슷한 작품: 영상 적재 이후 (scripts/build_video_similar.py 로 만든 목록, #167)
import_csv_if_exists "34/36 비슷한 작품" videos/similar K-Video/k_video_similar.csv

# 촬영지: 영상 적재 이후 (scripts/build_filming_locations.py · translate_filming_locations.py, #173)
import_csv_if_exists "35/36 촬영지" videos/filming-locations K-Video/k_video_filming_location.csv
import_csv_if_exists "36/36 촬영지 번역(en/ja/zh)" videos/filming-locations/translations K-Video/k_video_filming_location_translation.csv

echo
echo "적재 완료"
