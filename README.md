# K-Wave-Backend

K-컬처(K-Video, K-Pop, K-Food) 통합 큐레이션 API 서버. Spring Boot 3.5 / JPA / MySQL 8.4 / JDK 17.

## 로컬 실행

### 1. 준비물
- JDK 17
- Docker Desktop (실행 중이어야 한다)
- 3306 포트가 비어 있어야 한다 (다른 MySQL 이 3306 을 쓰고 있으면 먼저 끄거나 포트를 바꾼다)

### 2. DB 띄우기

```bash
docker compose up -d
```

저장소 루트의 `docker-compose.yml` 이 MySQL 8.4 컨테이너(`kwave-mysql`)를 만든다. 계정은 `root` / `1234`, DB 는 `kculture` 이다. 테이블은 직접 만들지 않는다. 앱이 시작할 때 Flyway 가 `K-wave/src/main/resources/db/migration` 의 SQL 중 아직 적용되지 않은 것만 순서대로 실행한다.

### 3. application.yml 만들기

`K-wave/src/main/resources/application.yml` 은 git 에 올라가지 않는다. 각자 만든다. DB 부분은 아래와 같이 적는다. 메일·JWT 값은 각자 채운다.

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/kculture?serverTimezone=Asia/Seoul
    username: root
    password: 1234
  jpa:
    hibernate:
      ddl-auto: validate
```

### 4. 앱 실행

```bash
cd K-wave
./gradlew bootRun
```

시작 로그에 `Successfully applied N migration` 이 보이면 스키마가 적용된 것이다.

### 5. 데이터 넣기

CSV 는 별도 저장소 `PKNU-K-Wave/K-Wave-Data` 에 있다. 받은 뒤 백엔드를 실행한 상태에서 스크립트로 한 번에 적재한다.

```bash
git clone https://github.com/PKNU-K-Wave/K-Wave-Data.git
bash scripts/load-data.sh <K-Wave-Data 폴더 경로>
```

- 아티스트 → OST 아티스트 → 영상 → 출연 순서 → 곡 → 문화 배경 → OST → 곡 장르·분위기 → 작품 번역 → 문화 배경 번역 → CO_STAR 순서로 호출하고, 단계마다 적재 건수를 보여 준다. 곡 단계는 수 분 걸린다.
- 작품 번역 CSV(`K-Video/k_video_translation.csv`)는 없으면 그 단계만 건너뛴다. 번역 CSV 를 새로 만들려면 TMDB 토큰을 환경변수 `TMDB_READ_TOKEN` 에 넣고 `python scripts/fetch_tmdb_translations.py <k_video_base.csv> <출력 CSV>` 를 실행한다.
- 문화 배경 번역 CSV(`K-Video/k_video_background_translation.csv`)도 없으면 건너뛴다. 새로 만들려면 Google AI Studio 키를 환경변수 `GEMINI_API_KEY` 에 넣고 `python scripts/translate_backgrounds.py <k_video_background.csv> <출력 CSV>` 를 실행한다. 무료 등급 한도에 걸려 멈추면 다음 날 같은 명령으로 이어서 한다.
- 이미 있는 데이터는 건너뛰므로 다시 실행해도 안전하다. 이미 적재된 DB 에 다시 실행하면 새로 생긴 단계(예: 출연 순서)만 채워진다.
- 백엔드를 실행하는 PC 에서 실행해야 한다(CSV 경로를 백엔드가 직접 읽는다). 백엔드 주소가 다르면 두 번째 인자로 준다: `bash scripts/load-data.sh <경로> http://localhost:8080`
- Windows 는 Git Bash 에서 실행한다.

## DB 스키마 변경 규칙

- **이미 적용된 마이그레이션 파일(`V1__init.sql` 등)은 절대 고치지 않는다.** 고치면 Flyway 가 체크섬 불일치로 앱 시작을 막는다.
- 컬럼 추가·변경은 `V2__설명.sql`, `V3__설명.sql` 처럼 **새 파일**로 쌓고, 엔티티 수정과 같은 PR 에 올린다.
- `ddl-auto` 는 `validate` 로 둔다. 엔티티와 DB 가 다르면 앱이 시작하지 않는다.

## DB 초기화 (데이터가 전부 지워진다)

스키마가 꼬였거나 처음부터 다시 하고 싶을 때만 쓴다.

```bash
docker compose down -v
docker compose up -d
```

`-v` 가 데이터 볼륨까지 삭제한다. 이후 앱을 실행하면 V1 부터 다시 적용되고, 데이터는 다시 적재해야 한다.

## 자주 겪는 문제

| 증상 | 원인 / 해결 |
|---|---|
| `port is already allocated` | 3306 을 다른 프로세스가 쓰고 있다. 그 MySQL 을 끄거나 포트를 바꾼다 |
| `Schema-validation: missing column` | 엔티티와 DB 가 다르다. 마이그레이션 파일을 새로 받았는지 확인하고, 안 되면 DB 초기화 |
| `Migration checksum mismatch` | 이미 적용된 마이그레이션 파일을 수정했다. 수정을 되돌리고 새 V 파일로 만든다 |
| `Cannot connect to the Docker daemon` | Docker Desktop 이 꺼져 있다 |
