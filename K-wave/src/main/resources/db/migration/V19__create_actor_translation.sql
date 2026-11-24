-- 배우 이름 번역 (K-Wave-Data K-Video/k_actor_name_translation.csv, en/ja/zh, TMDB 인물 이름 번역).
-- 한국어는 actor.name 원문을 쓰고, 번역이 없는 언어는 원문 이름으로 대신 보여 준다
CREATE TABLE `actor_translation` (
    `actor_id` INT          NOT NULL,
    `language` VARCHAR(5)   NOT NULL COMMENT 'en, ja, zh',
    `name`     VARCHAR(100) NOT NULL,
    `source`   VARCHAR(50)  NULL COMMENT '출처 (tmdb:en-US, tmdb:zh-CN, tmdb:zh-TW→간체 변환, tmdb:en-US 대체 등)',
    PRIMARY KEY (`actor_id`, `language`),
    CONSTRAINT `FK_actor_translation_actor` FOREIGN KEY (`actor_id`) REFERENCES `actor` (`actor_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
