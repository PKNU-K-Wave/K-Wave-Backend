-- 작품별 내용이 비슷한 작품 (K-Wave-Data K-Video/k_video_similar.csv, scripts/build_video_similar.py, #167).
-- 개요·한국적 배경 설명·장르를 임베딩해 코사인 유사도가 높은 작품을 드라마·영화 각각 30편까지 미리 계산해 둔다
-- (서버는 모델을 돌리지 않고 이 목록만 읽는다). 상세 화면의 연관 작품(같은 배우, CO_STAR)과는 다른 목록
CREATE TABLE `video_similar` (
    `content_id`         INT    NOT NULL COMMENT '기준 video.content_id',
    `similar_content_id` INT    NOT NULL COMMENT '비슷한 video.content_id',
    `rank_no`            INT    NOT NULL COMMENT '같은 유형(드라마·영화) 안에서 1 = 가장 비슷함',
    `score`              DOUBLE NOT NULL COMMENT '코사인 유사도',
    PRIMARY KEY (`content_id`, `similar_content_id`),
    CONSTRAINT `FK_video_similar_video` FOREIGN KEY (`content_id`) REFERENCES `video` (`content_id`) ON DELETE CASCADE,
    CONSTRAINT `FK_video_similar_target` FOREIGN KEY (`similar_content_id`) REFERENCES `video` (`content_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
