-- 그룹 멤버 상세 (K-Wave-Data K-Pop/k_music_member.csv)
-- V1 의 member(member_id, artist_id, name, photo_url) 에 영문 이름·순서·탈퇴 여부·사진 출처를 더한다.
-- 지금까지 적재된 멤버는 0행이라 (artist_id, name) 유니크를 바로 건다

ALTER TABLE `member`
    ADD COLUMN `name_en`       VARCHAR(100)  NULL COMMENT '영문 활동명' AFTER `name`,
    ADD COLUMN `member_order`  INT           NOT NULL DEFAULT 0 COMMENT '그룹 안 표시 순서 (1부터)' AFTER `name_en`,
    ADD COLUMN `is_former`     BOOLEAN       NOT NULL DEFAULT FALSE COMMENT '전 멤버 여부' AFTER `member_order`,
    MODIFY COLUMN `photo_url`  VARCHAR(1000) NULL,
    ADD COLUMN `photo_source`  VARCHAR(50)   NULL COMMENT '위키미디어 공용, Spotify, Deezer' AFTER `photo_url`,
    ADD COLUMN `photo_author`  VARCHAR(255)  NULL COMMENT '사진 작성자 (위키미디어는 화면에 표시)' AFTER `photo_source`,
    ADD COLUMN `photo_license` VARCHAR(100)  NULL AFTER `photo_author`,
    ADD COLUMN `photo_page`    VARCHAR(1000) NULL COMMENT '사진 원본 페이지' AFTER `photo_license`,
    ADD UNIQUE KEY `UQ_member_artist_name` (`artist_id`, `name`);
