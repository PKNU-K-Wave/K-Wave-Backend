-- 레시피·조리 단계 번역 (K-Wave-Data K-Food/k_recipe_translation.csv, k_recipe_step_translation.csv, en/ja/zh).
-- 한국어는 recipe·recipe_step 원문을 쓰고, 번역이 없는 언어는 한국어로 대신 보여 준다.
-- 단계 번역은 recipe_step 에 외래키를 걸지 않는다 (레시피 CSV 를 다시 적재하면 단계를 지우고 다시 만들기 때문. 같은 순번으로 다시 연결된다)
CREATE TABLE `recipe_translation` (
    `recipe_id`   INT          NOT NULL,
    `language`    VARCHAR(5)   NOT NULL COMMENT 'en, ja, zh',
    `name`        VARCHAR(300) NOT NULL,
    `ingredients` TEXT         NULL,
    `tip`         TEXT         NULL,
    `hash_tag`    VARCHAR(200) NULL,
    PRIMARY KEY (`recipe_id`, `language`),
    CONSTRAINT `FK_recipe_translation_recipe` FOREIGN KEY (`recipe_id`) REFERENCES `recipe` (`recipe_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `recipe_step_translation` (
    `recipe_id`   INT        NOT NULL,
    `step_order`  INT        NOT NULL,
    `language`    VARCHAR(5) NOT NULL COMMENT 'en, ja, zh',
    `description` TEXT       NOT NULL,
    PRIMARY KEY (`recipe_id`, `step_order`, `language`),
    CONSTRAINT `FK_recipe_step_translation_recipe` FOREIGN KEY (`recipe_id`) REFERENCES `recipe` (`recipe_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
