-- 작품 속 음식 장면 (K-Wave-Data K-Video/k_video_food.csv, #127).
-- 영상 → 음식 연결 자체는 content_relations(relation_type = 'FOOD_IN')에 두고, 장면 설명과 출처만 여기 둔다
CREATE TABLE `food_scene` (
    `relation_id` INT          NOT NULL COMMENT 'content_relations.relation_id (FOOD_IN)',
    `scene`       VARCHAR(300) NOT NULL COMMENT '음식이 나오는 장면 설명 (한국어 원문)',
    `source_url`  VARCHAR(500) NULL COMMENT '장면을 확인한 기사·자료 주소',
    PRIMARY KEY (`relation_id`),
    CONSTRAINT `FK_food_scene_relation` FOREIGN KEY (`relation_id`) REFERENCES `content_relations` (`relation_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 장면 설명 번역 (k_video_food_translation.csv, en/ja/zh). 번역이 없는 언어는 한국어 원문으로 대신 보여 준다
CREATE TABLE `food_scene_translation` (
    `relation_id` INT          NOT NULL,
    `language`    VARCHAR(5)   NOT NULL COMMENT 'en, ja, zh',
    `scene`       VARCHAR(500) NOT NULL,
    `source`      VARCHAR(50)  NULL COMMENT '출처 (machine = Gemini 기계 번역, 사람 검수 전)',
    PRIMARY KEY (`relation_id`, `language`),
    CONSTRAINT `FK_food_scene_translation_scene` FOREIGN KEY (`relation_id`) REFERENCES `food_scene` (`relation_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
