-- #104 유행 아이템 후보 AI 추천·자동 승인.
-- 거절 이유는 다음 Gemini 판단의 예시로 쓴다. AI 추천은 매일 수집 때 Gemini 가 같이 답한 값이다
ALTER TABLE `trend_item_candidate`
    ADD COLUMN `reject_reason`     VARCHAR(20)  NULL COMMENT 'NOT_TREND, NOT_KOREAN, AD, DUPLICATE, OTHER, LOW_SEARCH(검색량 미달 자동 거절), WITHDRAWN(승인 후 내림)' AFTER `status`,
    ADD COLUMN `ai_recommendation` VARCHAR(10)  NULL COMMENT 'APPROVE, HOLD (Gemini 추천, 못 받으면 NULL)' AFTER `reject_reason`,
    ADD COLUMN `ai_confidence`     VARCHAR(10)  NULL COMMENT 'HIGH, MEDIUM, LOW' AFTER `ai_recommendation`,
    ADD COLUMN `ai_reason`         VARCHAR(500) NULL COMMENT 'Gemini 가 쓴 추천 이유 한 줄' AFTER `ai_confidence`,
    ADD COLUMN `auto_approved`     TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '자동 승인했으면 1' AFTER `ai_reason`;

-- 이미 거절된 후보 중 검색량 기준(50) 미달은 서버가 정리한 것이라 사람 판단 예시에서 빠지게 표시한다
UPDATE `trend_item_candidate`
SET `reject_reason` = 'LOW_SEARCH'
WHERE `status` = 'REJECTED' AND `search_score` IS NOT NULL AND `search_score` < 50;

-- 내린 아이템은 HIDDEN. 공개 API·주간 검색 추이 갱신·CSV 내보내기에서 뺀다
ALTER TABLE `trend_item`
    MODIFY COLUMN `status` VARCHAR(10) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE(유행 중), PAST(유행 지남), HIDDEN(내림)';
