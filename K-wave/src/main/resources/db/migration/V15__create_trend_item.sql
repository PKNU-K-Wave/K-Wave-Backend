-- 요즘 한국 유행 아이템 (K-Wave-Data K-Trend/k_trend_item.csv, k_trend_item_translation.csv).
-- 아이템 선정·한국어 설명·예문은 팀이 CSV 로 넣고, 검색 추이(네이버 데이터랩)와 배지·상태는 서버가 매주 계산한다.
-- 예문은 한국어 그대로 두고(로마자 표기 포함) 언어별로 뜻만 번역한다
CREATE TABLE `trend_item` (
    `trend_item_id`      INT          NOT NULL AUTO_INCREMENT,
    `external_item_id`   VARCHAR(20)  NOT NULL COMMENT 'CSV item_id (T0001 ...)',
    `name`               VARCHAR(100) NOT NULL COMMENT '한국어 이름',
    `name_romanized`     VARCHAR(100) NULL,
    `category`           VARCHAR(20)  NOT NULL COMMENT 'FOOD, ITEM, PERSON, MEME, PLACE',
    `search_keywords`    VARCHAR(255) NOT NULL COMMENT '데이터랩 검색어, | 로 구분 (최대 20개)',
    `description`        TEXT         NULL COMMENT '한국어 설명',
    `example`            VARCHAR(500) NULL COMMENT '한국어 회화 예문',
    `example_romanized`  VARCHAR(500) NULL,
    `reference_url`      VARCHAR(500) NULL COMMENT '근거 기사',
    `image_url`          VARCHAR(500) NULL,
    `image_author`       VARCHAR(255) NULL,
    `image_license`      VARCHAR(100) NULL,
    `image_source_url`   VARCHAR(500) NULL,
    `started_on`         DATE         NOT NULL COMMENT '유행 시작 무렵. 검색 추이를 이 날부터 받는다',
    `status`             VARCHAR(10)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE(유행 중), PAST(유행 지남)',
    `badge`              VARCHAR(10)  NULL COMMENT 'RISING, STEADY, FADING (검색 추이를 받기 전엔 NULL)',
    `trend_updated_on`   DATE         NULL COMMENT '검색 추이 마지막 주의 끝(일요일)',
    PRIMARY KEY (`trend_item_id`),
    UNIQUE KEY `UQ_trend_item_external_id` (`external_item_id`),
    KEY `IDX_trend_item_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `trend_item_translation` (
    `trend_item_id`   INT          NOT NULL,
    `language`        VARCHAR(5)   NOT NULL COMMENT 'en, ja, zh',
    `name`            VARCHAR(100) NOT NULL,
    `description`     TEXT         NULL,
    `example_meaning` VARCHAR(500) NULL COMMENT '한국어 예문의 뜻',
    PRIMARY KEY (`trend_item_id`, `language`),
    CONSTRAINT `FK_trend_item_translation_item` FOREIGN KEY (`trend_item_id`) REFERENCES `trend_item` (`trend_item_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 주간 검색 비율. 아이템마다 따로 요청해서 그 아이템 기간 안의 최고점이 100 이다 (아이템끼리 비교하는 값이 아님)
CREATE TABLE `trend_item_search_point` (
    `trend_item_id` INT          NOT NULL,
    `week_start`    DATE         NOT NULL COMMENT '주 시작(월요일)',
    `ratio`         DECIMAL(7,3) NOT NULL,
    PRIMARY KEY (`trend_item_id`, `week_start`),
    CONSTRAINT `FK_trend_item_search_point_item` FOREIGN KEY (`trend_item_id`) REFERENCES `trend_item` (`trend_item_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
