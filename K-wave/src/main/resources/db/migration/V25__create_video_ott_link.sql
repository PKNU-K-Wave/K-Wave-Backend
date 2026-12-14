-- 작품별 OTT 바로가기 주소 (K-Wave-Data K-Video/k_video_ott.csv, 파이프라인 11번 단계 · Wikidata, #151).
-- 작품 하나에 OTT 마다 한 줄. 주소는 각 OTT 작품 페이지로 바로 가는 주소 (나라별 서비스 여부는 확인하지 않음)
CREATE TABLE `video_ott_link` (
    `content_id` INT          NOT NULL COMMENT 'video.content_id',
    `provider`   VARCHAR(20)  NOT NULL COMMENT 'netflix, disney',
    `url`        VARCHAR(500) NOT NULL COMMENT 'OTT 작품 페이지 주소',
    PRIMARY KEY (`content_id`, `provider`),
    CONSTRAINT `FK_video_ott_link_video` FOREIGN KEY (`content_id`) REFERENCES `video` (`content_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
