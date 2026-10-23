-- K-Wave-Data k_music_artist.csv / k_music_final.csv / k_ost.csv 에 있는데 그동안 안 쓰던 컬럼들 반영.
-- 장르는 별도 매핑 테이블 없이 원본 텍스트만 저장한다 (정규화·필터링은 추후 과제).
ALTER TABLE `artist`
    ADD COLUMN `itunes_id`      VARCHAR(50)  NULL COMMENT 'CSV itunes_id' AFTER `external_artist_id`,
    ADD COLUMN `generation`     VARCHAR(10)  NULL COMMENT 'CSV generation, 1세대~5세대' AFTER `itunes_id`,
    ADD COLUMN `debut_year`     INT UNSIGNED NULL COMMENT 'CSV debut_year (Hibernate Integer 매핑 위해 YEAR 대신 INT, video.vote_count 와 동일 패턴)' AFTER `generation`,
    ADD COLUMN `agency`         VARCHAR(100) NULL COMMENT 'CSV agency, 소속사' AFTER `debut_year`,
    ADD COLUMN `genres`         VARCHAR(255) NULL COMMENT 'CSV genres, 쉼표 구분 원본 텍스트' AFTER `agency`,
    ADD COLUMN `description`    TEXT         NULL COMMENT 'CSV description, 아티스트 소개' AFTER `genres`,
    ADD COLUMN `fandom_culture` TEXT         NULL COMMENT 'CSV fandom_culture' AFTER `description`,
    ADD COLUMN `track_total`    INT UNSIGNED NULL COMMENT 'CSV track_total, 디스코그래피 총 곡수' AFTER `fandom_culture`;

ALTER TABLE `song`
    ADD COLUMN `itunes_track_id` VARCHAR(50)  NULL COMMENT 'CSV itunes_track_id' AFTER `external_music_id`,
    ADD COLUMN `genre`           VARCHAR(50)  NULL COMMENT 'CSV genre, 원본 텍스트 (정규화 전)' AFTER `itunes_track_id`,
    ADD COLUMN `track_seconds`   INT UNSIGNED NULL COMMENT 'CSV track_time("3:37")를 초 단위로 변환' AFTER `genre`,
    ADD COLUMN `record_type`     VARCHAR(20)  NULL COMMENT 'CSV record_type, album/single/ep (k_music_final.csv 에만 있음)' AFTER `track_seconds`,
    ADD COLUMN `track_position`  INT UNSIGNED NULL COMMENT 'CSV track_position, 앨범 내 트랙 순서 (k_music_final.csv 에만 있음)' AFTER `record_type`,
    ADD COLUMN `track_count`     INT UNSIGNED NULL COMMENT 'CSV track_count, 앨범 총 트랙수 (k_music_final.csv 에만 있음)' AFTER `track_position`,
    ADD COLUMN `is_title_track`  BOOLEAN NOT NULL DEFAULT FALSE COMMENT 'CSV is_title=Y 여부, 타이틀곡 (k_music_final.csv 에만 있음)' AFTER `track_count`,
    ADD COLUMN `preview_url`     VARCHAR(500) NULL COMMENT 'CSV preview_url, 미리듣기 오디오 링크' AFTER `is_title_track`;
