-- 곡·아티스트 인기 지표 (K-Wave-Data k_song_popularity.csv, k_artist_popularity.csv, Last.fm 청취자 수).
-- 곡은 그 곡의 청취자 수, 아티스트는 상위 5곡 평균 청취자 수. Last.fm 에서 찾지 못하면 NULL.
-- 0~1 인기 점수로 바꾸는 계산은 개인화 추천 코드에서 한다 (로그 스케일, 일반 곡·OST 따로).
ALTER TABLE `song`
    ADD COLUMN `lastfm_listeners` INT NULL COMMENT 'Last.fm 청취자 수 (못 찾으면 NULL)' AFTER `preview_url`;

ALTER TABLE `artist`
    ADD COLUMN `lastfm_listeners` INT NULL COMMENT 'Last.fm 상위 5곡 평균 청취자 수 (못 찾으면 NULL)' AFTER `track_total`;
