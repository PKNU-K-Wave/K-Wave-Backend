-- 명대사 순번 (K-Wave-Data K-Video/k_video_famous_line.csv 의 순번). 작품 안에서 1, 2 ...
-- 번역 적재와 재실행 시 중복 확인에 (content_id, line_order) 를 쓴다.
-- 지금까지 적재된 명대사는 0행이라 NOT NULL 로 바로 추가한다
ALTER TABLE `famous_line`
    ADD COLUMN `line_order` INT NOT NULL COMMENT '작품 안 명대사 순번' AFTER `content_id`,
    ADD UNIQUE KEY `UQ_famous_line_content_order` (`content_id`, `line_order`);
