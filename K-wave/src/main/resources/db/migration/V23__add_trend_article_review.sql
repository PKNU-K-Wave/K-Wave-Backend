-- 트렌드 대표 기사 검증·설명 대조 (#131).
-- 후보·아이템마다 대표 기사(유행을 설명하는 기사)와 판단 이유, 아이템 설명이 그 기사로 확인되는지를 남긴다
ALTER TABLE `trend_item_candidate`
    ADD COLUMN `article_url`         VARCHAR(500)  NULL COMMENT '대표 기사 주소 (못 찾았으면 NULL)' AFTER `evidence`,
    ADD COLUMN `article_title`       VARCHAR(300)  NULL COMMENT '대표 기사 제목' AFTER `article_url`,
    ADD COLUMN `article_reason`      VARCHAR(500)  NULL COMMENT '대표 기사로 고른 이유 또는 못 찾은 이유' AFTER `article_title`,
    ADD COLUMN `description_verdict` VARCHAR(15)   NULL COMMENT 'SUPPORTED, PARTIAL, UNSUPPORTED (설명이 대표 기사로 확인되는지)' AFTER `article_reason`,
    ADD COLUMN `unsupported_claims`  VARCHAR(1000) NULL COMMENT '대표 기사로 확인되지 않는 설명 문장 (줄바꿈 구분)' AFTER `description_verdict`,
    ADD COLUMN `article_checked_at`  DATETIME      NULL COMMENT '마지막 대표 기사 판단 시각' AFTER `unsupported_claims`;

ALTER TABLE `trend_item_candidate`
    MODIFY COLUMN `reject_reason` VARCHAR(20) NULL
        COMMENT 'NOT_TREND, NOT_KOREAN, AD, DUPLICATE, OTHER, LOW_SEARCH, WITHDRAWN, NO_ARTICLE, DESCRIPTION_MISMATCH, EXPIRED';

-- 공개 아이템의 대표 기사 판단 (링크 자체는 기존 reference_url)
ALTER TABLE `trend_item`
    ADD COLUMN `article_title`       VARCHAR(300)  NULL COMMENT '대표 기사 제목' AFTER `reference_url`,
    ADD COLUMN `article_reason`      VARCHAR(500)  NULL COMMENT '대표 기사로 고른 이유' AFTER `article_title`,
    ADD COLUMN `description_verdict` VARCHAR(15)   NULL COMMENT 'SUPPORTED, PARTIAL, UNSUPPORTED' AFTER `article_reason`,
    ADD COLUMN `unsupported_claims`  VARCHAR(1000) NULL COMMENT '대표 기사로 확인되지 않는 설명 문장 (줄바꿈 구분)' AFTER `description_verdict`,
    ADD COLUMN `article_checked_at`  DATETIME      NULL COMMENT '마지막 자동 점검 시각' AFTER `unsupported_claims`,
    ADD COLUMN `reference_manual`    TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '관리자가 직접 지정한 링크 (자동 점검이 바꾸거나 내리지 않음)' AFTER `article_checked_at`;

-- 공개 아이템 자동 점검 기록 (서버 시작 시 1회 + 매주 월요일)
CREATE TABLE `trend_item_check_log` (
    `trend_item_check_log_id` INT          NOT NULL AUTO_INCREMENT,
    `trend_item_id`           INT          NOT NULL,
    `checked_at`              DATETIME     NOT NULL,
    `outcome`                 VARCHAR(20)  NOT NULL COMMENT 'KEPT, REPLACED, HIDDEN_NO_ARTICLE, HIDDEN_MISMATCH',
    `article_url`             VARCHAR(500) NULL,
    `article_title`           VARCHAR(300) NULL,
    `reason`                  VARCHAR(500) NULL,
    `description_verdict`     VARCHAR(15)  NULL,
    PRIMARY KEY (`trend_item_check_log_id`),
    KEY `IX_trend_item_check_log_checked_at` (`checked_at`),
    CONSTRAINT `FK_trend_item_check_log_item` FOREIGN KEY (`trend_item_id`) REFERENCES `trend_item` (`trend_item_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
