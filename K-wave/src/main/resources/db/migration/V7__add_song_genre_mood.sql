-- K-Wave-Data k_music_genre.csv (일반 곡 + OST 14,710곡, music_id 기준) 반영.
-- 기존 genre 컬럼(V5, 원본 텍스트)은 프론트 사용 여부 확인 전이라 그대로 둔다.
ALTER TABLE `song`
    ADD COLUMN `genre_main`   VARCHAR(20)  NULL COMMENT 'CSV genre_main, Dance/Ballad/Hip-Hop/Rock/R&B/Indie/Other' AFTER `genre`,
    ADD COLUMN `genre_sub`    VARCHAR(100) NULL COMMENT 'CSV genre_sub, 세부 장르' AFTER `genre_main`,
    ADD COLUMN `genre_scores` JSON         NULL COMMENT 'CSV genre_scores, 장르별 점수 {"Dance": 0.73, ...}' AFTER `genre_sub`,
    ADD COLUMN `mood_main`    VARCHAR(20)  NULL COMMENT 'CSV mood_main, happy/sad/calm/intense/romantic' AFTER `genre_scores`,
    ADD COLUMN `mood_scores`  JSON         NULL COMMENT 'CSV mood_scores, 분위기별 점수 {"happy": 0.97, ...}' AFTER `mood_main`;
