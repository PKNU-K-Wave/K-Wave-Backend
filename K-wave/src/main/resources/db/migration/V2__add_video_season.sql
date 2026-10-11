-- 영상 시즌 정보 (K-Wave-Data k_video_base.csv 의 시즌수 / 총에피소드수 / 시즌정보). 영화는 NULL.
ALTER TABLE `video`
    ADD COLUMN `season_count`   INT UNSIGNED NULL COMMENT 'CSV 시즌수 (드라마만)' AFTER `vote_average`,
    ADD COLUMN `total_episodes` INT UNSIGNED NULL COMMENT 'CSV 총에피소드수 (드라마만)' AFTER `season_count`,
    ADD COLUMN `season_info`    TEXT NULL COMMENT 'CSV 시즌정보 JSON 배열 [{no,name,eps,air}]' AFTER `total_episodes`;
