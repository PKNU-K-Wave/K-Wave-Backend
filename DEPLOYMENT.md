# 백엔드 배포

운영 구성: Nginx 가 프론트 정적 파일을 내보내고 `/api/` 요청을 백엔드(8080)로 넘긴다. 백엔드는 jar 로 실행하고 DB 는 MySQL 8.4 다.
자동 배포는 없다. GitHub Actions 는 테스트만 돌리고, 서버 반영은 서버 담당이 아래 순서로 직접 한다.

> ✋ 표시는 서버마다 다를 수 있어 서버 담당이 실제 값을 확인해야 하는 곳이다.

## 1. 배포 전 확인

- 배포할 커밋이 `develop`(또는 `main`)에 머지됐고 GitHub Actions `backend-test` 가 ✅ 인지 본다.
- 새 Flyway 마이그레이션(`K-wave/src/main/resources/db/migration/V*.sql`)이 있으면 **배포 전에 DB 를 백업**한다. 서버가 켜질 때 자동으로 적용되고 되돌리기 어렵다.

```bash
mysqldump -u <사용자> -p kculture > kculture-$(date +%Y%m%d-%H%M).sql   # ✋ 사용자 · DB 위치
```

## 2. 빌드

```bash
cd K-wave
./gradlew clean bootJar        # 결과: build/libs/*.jar (테스트는 Actions 에서 이미 통과)
```

## 3. 설정

`application.yml` 은 비밀값이 들어 있어 git 에 없다. 서버에 있는 파일을 그대로 쓰고, 값은 환경변수로 덮어쓸 수 있다(예: `jwt.secret` → `JWT_SECRET`).
**비밀값은 문서 · 이슈 · 커밋에 적지 않는다.**

| 구분 | 설정 이름 | 용도 |
|---|---|---|
| 필수 | `spring.datasource.url` · `username` · `password` | MySQL 접속 |
| 필수 | `jwt.secret` (`JWT_SECRET`) | 로그인 토큰 서명. 32바이트 이상, 기본값 사용 금지 |
| 필수 | `oauth.google.client-id` · `client-secret` · `redirect-uri` | Google 로그인 |
| 필수 | `spring.mail.host` · `port` · `username` · `password` | 인증 메일 발송. `host` 가 없으면 서버가 켜지지 않는다 |
| 선택 | `KWAVE_ALLOWED_ORIGINS` | 프론트를 다른 주소에서 띄울 때만(CORS). 같은 도메인이면 필요 없음 |
| 선택 | `TMDB_READ_TOKEN` · `GEMINI_API_KEY` · `OPENAI_API_KEY` · `NAVER_DATALAB_CLIENT_ID` · `NAVER_DATALAB_CLIENT_SECRET` | 데이터 수집 · 챗봇 · 유행 수집. 없으면 해당 기능만 꺼짐 |
| 선택 | `GEMINI_MODEL` · `GEMINI_FALLBACK_MODEL` | 유행 수집 Gemini 모델. 기본 `gemini-3.6-flash`, 막히면(과부하·시간 초과·하루 한도) 예비 `gemini-3-flash-preview`. 무료 한도는 모델마다 하루 20번 따로 |
| 선택 | `KWAVE_CHAT_AGENT_ENABLED` | 챗봇 AI 엔진(Gemini 도구 호출) 스위치. 기본 `false` — 꺼져 있으면 기존 규칙 기반 챗봇 그대로. 켜도 실패·시간 초과·하루 상한·크레딧 부족이면 자동으로 기존 챗봇이 답한다 |
| 선택 | `KWAVE_CHAT_GEMINI_API_KEY` | 챗봇 AI 엔진 전용 Gemini 키 (유료 프로젝트). 없으면 `GEMINI_API_KEY` 를 쓴다. 유행 수집 키와 나눠서 요금·한도를 따로 본다 |
| 선택 | `KWAVE_CHAT_AGENT_MODEL` · `KWAVE_CHAT_AGENT_DAILY_LIMIT` | AI 엔진 모델(기본 `gemini-3.1-flash-lite`)과 하루 질문 상한(기본 200, 넘으면 기존 챗봇) |
| 선택 | `KWAVE_CHAT_AGENT_TRACE` | 응답에 도구 호출 기록(`toolCalls`)을 넣는다. 평가 채점용이라 운영은 `false`(기본) |
| 선택 | `LOGGING_FILE_PATH` | 지정하면 그 폴더에 로그 파일을 남기고 10MB 마다 나눠 7일 보관 |
| 선택 | `LOGGING_LEVEL_ORG_HIBERNATE_SQL=info` | 운영에서 SQL 로그 끄기 |

## 4. 교체 · 실행

```bash
# ✋ 실행 방식(systemd · nohup 등)과 jar 위치는 서버 담당이 확인
cp app.jar app.jar.prev                     # 되돌리기용으로 이전 버전 보관
cp K-wave/build/libs/<새 jar> app.jar
# 기존 프로세스를 멈추고 다시 실행
java -jar app.jar
```

## 5. 확인

```bash
curl localhost:8080/actuator/health          # {"status":"UP"} 이면 서버 · DB 정상
```

| 응답 | 뜻 | 할 일 |
|---|---|---|
| `{"status":"UP"}` | 정상 | 아래 화면 점검으로 |
| `{"status":"DOWN"}` (503) | DB 연결 문제 | MySQL 상태 · 접속 설정 확인 |
| 응답 없음 | 서버가 안 떴음 | 실행 로그 확인 |

`/actuator/health` 는 서버 안에서만 확인한다(Nginx 로 외부에 열지 않는다).

화면 점검: 영상 목록 · 검색 · 상세 → Google 로그인 → 찜 → For You → 챗봇.

## 6. 되돌리기

```bash
cp app.jar.prev app.jar   # 이전 버전으로 교체 후 다시 실행
```

새 버전에서 Flyway 마이그레이션이 적용됐다면 jar 만 되돌려서는 DB 가 맞지 않을 수 있다. 1단계의 백업으로 DB 도 함께 되돌린다.
