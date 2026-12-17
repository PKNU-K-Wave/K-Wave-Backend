-- 작품별 유튜브 예고편 (K-Wave-Data K-Video/k_video_trailer.csv, 파이프라인 12번 단계 · TMDB, #161).
-- 작품 하나에 한 줄. 다른 사이트에서 재생 가능한 영상만 들어온다 (파이프라인이 유튜브 oEmbed 로 확인)
CREATE TABLE `video_trailer` (
    `content_id`  INT          NOT NULL COMMENT 'video.content_id',
    `youtube_key` VARCHAR(11)  NOT NULL COMMENT '유튜브 영상 번호 (watch?v= 뒤 11자)',
    `kind`        VARCHAR(10)  NOT NULL COMMENT 'Trailer, Teaser',
    `language`    VARCHAR(5)   NULL     COMMENT 'en, ko',
    `name`        VARCHAR(300) NULL     COMMENT '영상 이름 (화면 낭독기용 설명)',
    PRIMARY KEY (`content_id`),
    CONSTRAINT `FK_video_trailer_video` FOREIGN KEY (`content_id`) REFERENCES `video` (`content_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
