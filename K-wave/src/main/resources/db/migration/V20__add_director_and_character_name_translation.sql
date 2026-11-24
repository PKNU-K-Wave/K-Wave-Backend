-- 감독·배역 이름 번역 (#116).
-- 감독: 영상에 감독 TMDB 인물 ID 를 두고(기본 CSV 감독_ID, 출연 순서 채우기 단계에서 기존 영상도 채움),
--       TMDB 인물 이름 번역을 인물 ID 기준으로 둔다 (K-Video/k_director_name_translation.csv, en/ja/zh)
-- 배역: 같은 한국어 배역 이름은 같은 영문 표기를 쓰므로 한국어 원문 기준으로 둔다 (K-Video/k_character_name_translation.csv)
ALTER TABLE `video`
    ADD COLUMN `director_tmdb_id` BIGINT NULL COMMENT '감독 TMDB 인물 ID' AFTER `director`;

CREATE TABLE `director_translation` (
    `tmdb_person_id` BIGINT       NOT NULL,
    `language`       VARCHAR(5)   NOT NULL COMMENT 'en, ja, zh',
    `name`           VARCHAR(100) NOT NULL,
    `source`         VARCHAR(50)  NULL COMMENT '출처 (tmdb:en-US, tmdb:zh-CN, tmdb:zh-TW→간체 변환, tmdb:en-US 대체 등)',
    PRIMARY KEY (`tmdb_person_id`, `language`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 배역 원문은 글자 하나만 달라도 다른 배역이라 대소문자·악센트를 구분하는 바이너리 콜레이션을 쓴다
CREATE TABLE `character_name_translation` (
    `name_ko` VARCHAR(255) NOT NULL COMMENT '배역 이름 원문 (공백은 한 칸으로 정리한 값)',
    `name_en` VARCHAR(255) NOT NULL COMMENT '영문 표기. en·ja·zh 화면 모두 이 값을 쓴다',
    `method`  VARCHAR(10)  NULL COMMENT 'rule (로마자 규칙 변환) / gemini',
    PRIMARY KEY (`name_ko`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;
