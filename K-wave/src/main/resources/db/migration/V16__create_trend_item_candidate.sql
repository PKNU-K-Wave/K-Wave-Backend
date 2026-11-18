-- 유행 아이템 후보. 서버가 매일 뉴스·인기 검색어에서 모으고 Gemini 가 추린 초안이다.
-- 관리 페이지(/admin/trends)에서 사람이 승인하면 trend_item 으로 등록되고(번역·이미지·검색 추이 자동), 그 전에는 앱에 노출하지 않는다
CREATE TABLE `trend_item_candidate` (
    `trend_item_candidate_id` INT          NOT NULL AUTO_INCREMENT,
    `name`                    VARCHAR(100) NOT NULL COMMENT '한국어 이름',
    `normalized_name`         VARCHAR(100) NOT NULL COMMENT '공백 제거·소문자. 같은 후보를 다시 올리지 않는 기준',
    `name_romanized`          VARCHAR(100) NULL,
    `category`                VARCHAR(20)  NOT NULL COMMENT 'FOOD, ITEM, PERSON, MEME, PLACE',
    `search_keywords`         VARCHAR(255) NOT NULL COMMENT '데이터랩 검색어, | 로 구분',
    `description`             TEXT         NULL COMMENT '한국어 설명 초안',
    `example`                 VARCHAR(500) NULL,
    `example_romanized`       VARCHAR(500) NULL,
    `evidence`                TEXT         NULL COMMENT '근거 기사 JSON 배열 [{source, title, url}] (최대 10개)',
    `image_url`               VARCHAR(500) NULL COMMENT '위키미디어 자동 검색 이미지 후보',
    `image_author`            VARCHAR(255) NULL,
    `image_license`           VARCHAR(100) NULL,
    `image_source_url`        VARCHAR(500) NULL,
    `first_seen_on`           DATE         NOT NULL,
    `last_seen_on`            DATE         NOT NULL,
    `mention_count`           INT          NOT NULL DEFAULT 1 COMMENT '근거 기사가 잡힌 누적 횟수',
    `status`                  VARCHAR(10)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING, APPROVED, REJECTED',
    `reviewed_at`             DATETIME     NULL,
    `trend_item_id`           INT          NULL COMMENT '승인으로 만든 아이템',
    PRIMARY KEY (`trend_item_candidate_id`),
    UNIQUE KEY `UQ_trend_item_candidate_name` (`normalized_name`),
    KEY `IDX_trend_item_candidate_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 아이템 출처: CSV(팀이 고른 것), CANDIDATE(후보 승인)
ALTER TABLE `trend_item`
    ADD COLUMN `source` VARCHAR(10) NOT NULL DEFAULT 'CSV' COMMENT 'CSV, CANDIDATE' AFTER `external_item_id`;

-- 승인 시 서버가 Gemini 로 만든 번역은 사람 검수 전이라 표시한다
ALTER TABLE `trend_item_translation`
    ADD COLUMN `machine_translated` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '검수 전 자동 번역' AFTER `example_meaning`;
