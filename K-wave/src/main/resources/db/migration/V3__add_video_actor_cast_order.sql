-- 출연진 표시 순서 (CSV 배우1~배우5 순서 = 원본 크레딧 순서, 1 이 주연). 기존 행은 NULL 이며 보정 API 로 채운다.
ALTER TABLE `video_actor`
    ADD COLUMN `cast_order` INT NULL COMMENT '출연 순서 (1 이 주연)' AFTER `character_name`;
