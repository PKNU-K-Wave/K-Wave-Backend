-- =====================================================================
-- V1__init.sql — K-Wave 초기 스키마 (Flyway 가 빈 DB 에 한 번만 적용)
-- 기준: com.init.kwave 엔티티 / ddl-auto=validate
-- DB(kculture) 생성은 docker-compose 의 MYSQL_DATABASE 가 맡는다.
-- 이후 스키마 변경은 이 파일을 고치지 말고 V2__...sql 로 새로 쌓는다.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. 카테고리 계층
-- ---------------------------------------------------------------------

CREATE TABLE `category` (
    `category_id` INT NOT NULL AUTO_INCREMENT,
    `code`        VARCHAR(20) NOT NULL COMMENT 'VIDEO, POP, FOOD',
    PRIMARY KEY (`category_id`),
    UNIQUE KEY `UQ_category_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- [변경] code COMMENT 를 코드가 실제로 조회하는 값 집합으로 교체 (IDOL 제거, ARTIST 추가)
CREATE TABLE `subcategory` (
    `subcategory_id` INT NOT NULL AUTO_INCREMENT,
    `category_id`    INT NOT NULL,
    `code`           VARCHAR(20) NOT NULL COMMENT 'MOVIE, DRAMA, ARTIST, SONG, FOOD',
    PRIMARY KEY (`subcategory_id`),
    UNIQUE KEY `UQ_subcategory_code` (`code`),
    CONSTRAINT `FK_subcategory_category`
        FOREIGN KEY (`category_id`) REFERENCES `category`(`category_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `category_translation` (
    `category_id` INT NOT NULL,
    `language`    VARCHAR(5) NOT NULL COMMENT 'ko, en, zh, ja',
    `name`        VARCHAR(100) NOT NULL,
    PRIMARY KEY (`category_id`, `language`),
    CONSTRAINT `FK_category_translation_category`
        FOREIGN KEY (`category_id`) REFERENCES `category`(`category_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `subcategory_translation` (
    `subcategory_id` INT NOT NULL,
    `language`       VARCHAR(5) NOT NULL,
    `name`           VARCHAR(100) NOT NULL,
    PRIMARY KEY (`subcategory_id`, `language`),
    CONSTRAINT `FK_subcategory_translation_subcategory`
        FOREIGN KEY (`subcategory_id`) REFERENCES `subcategory`(`subcategory_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------
-- 2. 중앙 허브
-- ---------------------------------------------------------------------

CREATE TABLE `content` (
    `content_id`     INT NOT NULL AUTO_INCREMENT,
    `subcategory_id` INT NOT NULL,
    `tmdb_id`        BIGINT NULL,
    PRIMARY KEY (`content_id`),
    UNIQUE KEY `UQ_content_tmdb_id` (`tmdb_id`),
    CONSTRAINT `FK_content_subcategory`
        FOREIGN KEY (`subcategory_id`) REFERENCES `subcategory`(`subcategory_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `content_translation` (
    `content_id`  INT NOT NULL,
    `language`    VARCHAR(5) NOT NULL,
    `title`       VARCHAR(255) NOT NULL,
    `description` TEXT NULL,
    PRIMARY KEY (`content_id`, `language`),
    CONSTRAINT `FK_content_translation_content`
        FOREIGN KEY (`content_id`) REFERENCES `content`(`content_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `content_relations` (
    `relation_id`       INT NOT NULL AUTO_INCREMENT,
    `source_content_id` INT NOT NULL COMMENT '출발점 (큰 콘텐츠: 드라마/영화)',
    `target_content_id` INT NOT NULL COMMENT '도착점 (작은 콘텐츠: 음식/음악)',
    `relation_type`     VARCHAR(50) NOT NULL COMMENT 'FOOD_IN, OST_OF 등',
    PRIMARY KEY (`relation_id`),
    UNIQUE KEY `UQ_content_relations` (`source_content_id`, `target_content_id`, `relation_type`),
    CONSTRAINT `FK_content_relations_source`
        FOREIGN KEY (`source_content_id`) REFERENCES `content`(`content_id`),
    CONSTRAINT `FK_content_relations_target`
        FOREIGN KEY (`target_content_id`) REFERENCES `content`(`content_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------
-- 3. 인물 / K-POP
-- ---------------------------------------------------------------------

-- [변경] external_artist_id 추가(BLOCKER 해소) + content_id NOT NULL
CREATE TABLE `artist` (
    `artist_id`          INT NOT NULL AUTO_INCREMENT,
    `content_id`         INT NOT NULL COMMENT 'Artist.java:24-26 @JoinColumn(nullable=false)',
    `external_artist_id` VARCHAR(255) NOT NULL COMMENT 'CSV artist_id, Song<->Artist 매핑 외부키',
    `name`               VARCHAR(100) NOT NULL,
    `is_group`           BOOLEAN NOT NULL DEFAULT FALSE,
    `rep_img_url`        VARCHAR(500) NULL,
    `fandom_name`        VARCHAR(100) NULL,
    `instagram_url`      VARCHAR(500) NULL,
    PRIMARY KEY (`artist_id`),
    UNIQUE KEY `UQ_artist_external_artist_id` (`external_artist_id`),
    CONSTRAINT `FK_artist_content`
        FOREIGN KEY (`content_id`) REFERENCES `content`(`content_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `member` (
    `member_id` INT NOT NULL AUTO_INCREMENT,
    `artist_id` INT NOT NULL,
    `name`      VARCHAR(100) NOT NULL,
    `photo_url` VARCHAR(500) NULL,
    PRIMARY KEY (`member_id`),
    CONSTRAINT `FK_member_artist`
        FOREIGN KEY (`artist_id`) REFERENCES `artist`(`artist_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `song` (
    `song_id`       INT NOT NULL AUTO_INCREMENT,
    `content_id`    INT NOT NULL,
    `artist_id`     INT NOT NULL,
    `title`         VARCHAR(255) NOT NULL,
    `album_img_url` VARCHAR(500) NULL,
    `release_date`  DATE NULL,
    `featuring`     VARCHAR(255) NULL COMMENT '피처링 정보 텍스트 저장',
    `external_music_id` VARCHAR(255) NOT NULL COMMENT 'CSV music_id (재적재 시 중복 방지)',
    PRIMARY KEY (`song_id`),
    UNIQUE KEY `UQ_song_external_music_id` (`external_music_id`),
    CONSTRAINT `FK_song_content`
        FOREIGN KEY (`content_id`) REFERENCES `content`(`content_id`),
    CONSTRAINT `FK_song_artist`
        FOREIGN KEY (`artist_id`) REFERENCES `artist`(`artist_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------
-- 4. 영상
-- ---------------------------------------------------------------------

-- [변경] vote_count, vote_average 추가 (CSV 데이터 수용)
CREATE TABLE `video` (
    `content_id`   INT NOT NULL,
    `title`        VARCHAR(255) NOT NULL,
    `release_date` DATE NULL,
    `director`     VARCHAR(100) NULL,
    `poster_url`   TEXT NULL,
    `vote_count`   INT UNSIGNED NULL COMMENT 'CSV 투표수 (TMDB vote_count)',
    `vote_average` DECIMAL(5,3) NULL COMMENT 'CSV 점수 0.000~10.000 (TMDB vote_average)',
    PRIMARY KEY (`content_id`),
    CONSTRAINT `FK_video_content`
        FOREIGN KEY (`content_id`) REFERENCES `content`(`content_id`),
    CONSTRAINT `CK_video_vote_average` CHECK (`vote_average` IS NULL OR `vote_average` BETWEEN 0 AND 10),
    -- [변경] 평점/개봉일 정렬 페이지네이션용 인덱스
    INDEX `IX_video_vote_avg` (`vote_average` DESC),
    INDEX `IX_video_release_date` (`release_date` DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `genre` (
    `genre_id` INT NOT NULL AUTO_INCREMENT,
    `name`     VARCHAR(50) NOT NULL,
    PRIMARY KEY (`genre_id`),
    UNIQUE KEY `UQ_genre_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `video_genre` (
    `content_id` INT NOT NULL,
    `genre_id`   INT NOT NULL,
    PRIMARY KEY (`content_id`, `genre_id`),
    CONSTRAINT `FK_video_genre_video`
        FOREIGN KEY (`content_id`) REFERENCES `video`(`content_id`),
    CONSTRAINT `FK_video_genre_genre`
        FOREIGN KEY (`genre_id`) REFERENCES `genre`(`genre_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `actor` (
    `actor_id`       INT NOT NULL AUTO_INCREMENT,
    `tmdb_person_id` BIGINT NULL COMMENT 'TMDB 인물 ID',
    `name`           VARCHAR(100) NOT NULL,
    `profile_url`    VARCHAR(500) NULL,
    PRIMARY KEY (`actor_id`),
    UNIQUE KEY `UQ_actor_tmdb_person` (`tmdb_person_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- [변경] character_name 추가 (배우 적재 코드 작성 전에 확정)
CREATE TABLE `video_actor` (
    `actor_id`       INT NOT NULL,
    `content_id`     INT NOT NULL,
    `character_name` VARCHAR(255) NULL COMMENT 'CSV 배우 배역명',
    PRIMARY KEY (`actor_id`, `content_id`),
    CONSTRAINT `FK_video_actor_actor`
        FOREIGN KEY (`actor_id`) REFERENCES `actor`(`actor_id`),
    CONSTRAINT `FK_video_actor_video`
        FOREIGN KEY (`content_id`) REFERENCES `video`(`content_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `video_cultural_background` (
    `content_id`      INT NOT NULL,
    `language`        VARCHAR(5) NOT NULL DEFAULT 'ko',
    `background_text` TEXT NOT NULL COMMENT '작품 이해를 돕는 한국적 배경 설명',
    PRIMARY KEY (`content_id`, `language`),
    CONSTRAINT `FK_video_cultural_background_video`
        FOREIGN KEY (`content_id`) REFERENCES `video`(`content_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `famous_line` (
    `line_id`    INT NOT NULL AUTO_INCREMENT,
    `content_id` INT NOT NULL,
    `line_text`  TEXT NOT NULL,
    PRIMARY KEY (`line_id`),
    CONSTRAINT `FK_famous_line_video`
        FOREIGN KEY (`content_id`) REFERENCES `video`(`content_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `famous_line_translation` (
    `line_id`   INT NOT NULL,
    `language`  VARCHAR(5) NOT NULL,
    `line_text` TEXT NOT NULL,
    PRIMARY KEY (`line_id`, `language`),
    CONSTRAINT `FK_famous_line_translation_line`
        FOREIGN KEY (`line_id`) REFERENCES `famous_line`(`line_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `food` (
    `content_id` INT NOT NULL,
    `name`       VARCHAR(100) NOT NULL,
    PRIMARY KEY (`content_id`),
    CONSTRAINT `FK_food_content`
        FOREIGN KEY (`content_id`) REFERENCES `content`(`content_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ---------------------------------------------------------------------
-- 5. 회원 인증 (JWT 로그인/회원가입) — content 중앙 허브와 무관한 별도 도메인
-- ---------------------------------------------------------------------

CREATE TABLE `app_user` (
    `user_id`    INT NOT NULL AUTO_INCREMENT,
    `username`   VARCHAR(20) NOT NULL COMMENT '로그인 아이디, 영문/숫자 4~20자',
    `password`   VARCHAR(255) NULL COMMENT 'BCrypt 해시, 소셜 전용 계정은 NULL',
    `name`       VARCHAR(100) NOT NULL,
    `email`      VARCHAR(255) NOT NULL,
    `created_at` DATETIME NOT NULL,
    PRIMARY KEY (`user_id`),
    UNIQUE KEY `UQ_app_user_username` (`username`),
    UNIQUE KEY `UQ_app_user_email` (`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `email_verification` (
    `verification_id` INT NOT NULL AUTO_INCREMENT,
    `email`            VARCHAR(255) NOT NULL,
    `code`             VARCHAR(6) NOT NULL,
    `purpose`          VARCHAR(20) NOT NULL COMMENT 'FIND_ID, RESET_PW',
    `verified`         BOOLEAN NOT NULL DEFAULT FALSE,
    `expires_at`       DATETIME NOT NULL,
    `created_at`       DATETIME NOT NULL,
    PRIMARY KEY (`verification_id`),
    INDEX `IX_email_verification_lookup` (`email`, `purpose`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `refresh_token` (
    `refresh_token_id` INT NOT NULL AUTO_INCREMENT,
    `user_id`           INT NOT NULL,
    `token`             VARCHAR(500) NOT NULL,
    `expires_at`        DATETIME NOT NULL,
    `created_at`        DATETIME NOT NULL,
    PRIMARY KEY (`refresh_token_id`),
    UNIQUE KEY `UQ_refresh_token_token` (`token`),
    CONSTRAINT `FK_refresh_token_user`
        FOREIGN KEY (`user_id`) REFERENCES `app_user`(`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `user_oauth` (
    `user_oauth_id`    INT NOT NULL AUTO_INCREMENT,
    `user_id`          INT NOT NULL,
    `provider`         VARCHAR(20) NOT NULL COMMENT 'GOOGLE',
    `provider_user_id` VARCHAR(255) NOT NULL COMMENT '제공자 고유 식별자(Google sub)',
    `created_at`       DATETIME NOT NULL,
    PRIMARY KEY (`user_oauth_id`),
    UNIQUE KEY `UQ_user_oauth_provider_user` (`provider`, `provider_user_id`),
    CONSTRAINT `FK_user_oauth_user`
        FOREIGN KEY (`user_id`) REFERENCES `app_user`(`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =====================================================================
-- 6. 기준(시드) 데이터
--   없으면: CSV 적재 3종이 findByCode 에서 전부 예외로 실패하고,
--           GET /api/v1/contents/{id} 가 번역행 부재로 404 를 낸다.
--   INSERT IGNORE 로 멱등 보장.
-- =====================================================================

INSERT IGNORE INTO `category` (`code`) VALUES ('VIDEO'), ('POP');

INSERT IGNORE INTO `category_translation` (`category_id`, `language`, `name`)
SELECT c.`category_id`, t.`lang`, t.`label`
FROM `category` c
JOIN (
          SELECT 'VIDEO' AS cat_code, 'ko' AS lang, '영상'    AS label
    UNION ALL SELECT 'VIDEO',          'en',        'K-Video'
    UNION ALL SELECT 'POP',            'ko',        '케이팝'
    UNION ALL SELECT 'POP',            'en',        'K-POP'
) t ON t.cat_code = c.`code`;

INSERT IGNORE INTO `subcategory` (`category_id`, `code`)
SELECT c.`category_id`, t.`sub_code`
FROM `category` c
JOIN (
          SELECT 'VIDEO' AS cat_code, 'MOVIE'  AS sub_code
    UNION ALL SELECT 'VIDEO',          'DRAMA'
    UNION ALL SELECT 'POP',            'ARTIST'
    UNION ALL SELECT 'POP',            'SONG'
) t ON t.cat_code = c.`code`;

INSERT IGNORE INTO `subcategory_translation` (`subcategory_id`, `language`, `name`)
SELECT s.`subcategory_id`, t.`lang`, t.`label`
FROM `subcategory` s
JOIN (
          SELECT 'MOVIE'  AS sub_code, 'ko' AS lang, '영화'      AS label
    UNION ALL SELECT 'MOVIE',           'en',        'Movie'
    UNION ALL SELECT 'DRAMA',           'ko',        '드라마'
    UNION ALL SELECT 'DRAMA',           'en',        'Drama'
    UNION ALL SELECT 'ARTIST',          'ko',        '아티스트'
    UNION ALL SELECT 'ARTIST',          'en',        'Artist'
    UNION ALL SELECT 'SONG',            'ko',        '곡'
    UNION ALL SELECT 'SONG',            'en',        'Song'
) t ON t.sub_code = s.`code`;
