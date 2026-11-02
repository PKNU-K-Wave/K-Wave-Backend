-- 아티스트 소개·팬덤의 en/zh/ja 번역 (K-Wave-Data k_artist_translation.csv, AI 번역).
-- 한국어 원문은 artist 테이블에 그대로 두고, 번역만 언어별 1행으로 저장한다.
CREATE TABLE `artist_translation` (
    `artist_id`      INT          NOT NULL,
    `language`       VARCHAR(5)   NOT NULL,
    `description`    TEXT         NULL COMMENT '아티스트 소개',
    `fandom_name`    VARCHAR(100) NULL COMMENT '팬덤명 (공식 팬덤명이 없으면 NULL)',
    `fandom_culture` TEXT         NULL COMMENT '팬덤 문화',
    PRIMARY KEY (`artist_id`, `language`),
    CONSTRAINT `FK_artist_translation_artist`
        FOREIGN KEY (`artist_id`) REFERENCES `artist`(`artist_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
