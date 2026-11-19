-- 유행 아이템 후보의 검색량 점수. 최근 8주 후보 최고 검색 비율 ÷ 기준 키워드("떡볶이") 평균 × 100.
-- 50 미만 후보는 저장하지 않는다. 데이터랩 장애·키 없음으로 못 구하면 NULL 로 저장하고 관리 페이지에 "점수 없음"으로 보인다
ALTER TABLE `trend_item_candidate`
    ADD COLUMN `search_score` DECIMAL(8,1) NULL COMMENT '떡볶이 대비 검색량 % (못 구하면 NULL)' AFTER `mention_count`;
