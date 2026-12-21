-- 작품 촬영지 (K-Wave-Data K-Video/k_video_filming_location.csv, scripts/build_filming_locations.py, #173).
-- 영화는 한국영상자료원 영화 로케이션 촬영이력, 드라마는 Gemini + 구글 검색으로 근거가 있는 곳만 모았다.
-- 사진·좌표는 관광공사 관광지와 이름이 맞는 곳에만 있고, 지도는 구글맵 링크(좌표 또는 '장소 이름 + 시·도' 검색)
CREATE TABLE `filming_location` (
    `location_id` INT          NOT NULL AUTO_INCREMENT,
    `content_id`  INT          NOT NULL COMMENT 'video.content_id',
    `place_name`  VARCHAR(100) NOT NULL COMMENT '장소 이름 (한국어)',
    `region`      VARCHAR(10)  NULL COMMENT '시·도 (서울, 경기, 전북 …)',
    `scene`       VARCHAR(500) NULL COMMENT '그 장소에서 찍은 장면 (한국어 원문)',
    `latitude`    DOUBLE       NULL,
    `longitude`   DOUBLE       NULL,
    `image_url`   VARCHAR(500) NULL COMMENT '관광공사 관광지 사진',
    `map_url`     VARCHAR(500) NOT NULL COMMENT '구글맵 링크',
    `sort_order`  INT          NOT NULL COMMENT 'CSV 에 나온 순서 (작품 안에서)',
    PRIMARY KEY (`location_id`),
    UNIQUE KEY `UK_filming_location_place` (`content_id`, `place_name`),
    CONSTRAINT `FK_filming_location_video` FOREIGN KEY (`content_id`) REFERENCES `video` (`content_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 장소 이름·시·도·장면 번역 (k_video_filming_location_translation.csv, en/ja/zh). 번역이 없는 언어는 한국어로 보여 준다
CREATE TABLE `filming_location_translation` (
    `location_id` INT           NOT NULL,
    `language`    VARCHAR(5)    NOT NULL COMMENT 'en, ja, zh',
    `place_name`  VARCHAR(200)  NOT NULL,
    `region`      VARCHAR(50)   NULL,
    `scene`       VARCHAR(1000) NULL,
    `source`      VARCHAR(50)   NULL COMMENT '출처 (machine = Gemini 기계 번역, 사람 검수 전)',
    PRIMARY KEY (`location_id`, `language`),
    CONSTRAINT `FK_filming_location_translation_location` FOREIGN KEY (`location_id`) REFERENCES `filming_location` (`location_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
