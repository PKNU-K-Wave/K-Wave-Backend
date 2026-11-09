-- 대표 한식과 조리식품 레시피 (K-Wave-Data K-Food/k_food.csv, k_food_translation.csv, k_recipe.csv, k_recipe_step.csv).
-- 음식은 content 허브에 FOOD 세부유형으로 들어가고, 레시피는 음식에 딸린 하위 데이터라 content 에 넣지 않는다.

-- 1. FOOD 카테고리·세부유형 시드 (V1 은 VIDEO·POP 만 넣었다)
INSERT IGNORE INTO `category` (`code`) VALUES ('FOOD');

INSERT IGNORE INTO `category_translation` (`category_id`, `language`, `name`)
SELECT c.`category_id`, t.`lang`, t.`label`
FROM `category` c
JOIN (
          SELECT 'ko' AS lang, '음식' AS label
    UNION ALL SELECT 'en', 'K-Food'
) t
WHERE c.`code` = 'FOOD';

INSERT IGNORE INTO `subcategory` (`category_id`, `code`)
SELECT c.`category_id`, 'FOOD' FROM `category` c WHERE c.`code` = 'FOOD';

INSERT IGNORE INTO `subcategory_translation` (`subcategory_id`, `language`, `name`)
SELECT s.`subcategory_id`, t.`lang`, t.`label`
FROM `subcategory` s
JOIN (
          SELECT 'ko' AS lang, '음식' AS label
    UNION ALL SELECT 'en', 'Food'
) t
WHERE s.`code` = 'FOOD';

-- 2. 음식 분류 코드와 다국어 이름 (영상 genre_code 와 같은 방식)
CREATE TABLE `food_category` (
    `code`       VARCHAR(20) NOT NULL COMMENT 'RICE, NOODLE, SOUP ...',
    `sort_order` INT NOT NULL COMMENT '분류 목록 표시 순서',
    `name_ko`    VARCHAR(50) NOT NULL,
    `name_en`    VARCHAR(50) NOT NULL,
    `name_zh`    VARCHAR(50) NOT NULL,
    `name_ja`    VARCHAR(50) NOT NULL,
    PRIMARY KEY (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `food_category` (`code`, `sort_order`, `name_ko`, `name_en`, `name_zh`, `name_ja`) VALUES
    ('RICE',      1,  '밥·죽',        'Rice & Porridge',       '饭·粥',     'ご飯・お粥'),
    ('NOODLE',    2,  '면·만두',      'Noodles & Dumplings',   '面·饺子',   '麺・餃子'),
    ('SOUP',      3,  '국·탕',        'Soups',                 '汤',        'スープ'),
    ('STEW',      4,  '찌개·전골',    'Stews & Hot Pots',      '炖锅·火锅', 'チゲ・鍋'),
    ('GRILL',     5,  '구이·볶음·찜', 'Grilled & Braised',     '烤·炒·炖',  '焼き物・炒め物・蒸し物'),
    ('SIDE',      6,  '반찬·김치',    'Side Dishes & Kimchi',  '小菜·泡菜', 'おかず・キムチ'),
    ('STREET',    7,  '분식',         'Street Food',           '小吃',      '屋台料理'),
    ('RICE_CAKE', 8,  '떡',           'Rice Cakes',            '年糕',      'お餅'),
    ('DESSERT',   9,  '후식·한과',    'Desserts',              '甜点',      'デザート'),
    ('DRINK',     10, '음료·주류',    'Drinks',                '饮品',      '飲み物');

-- 3. 음식 (V1 의 content_id, name 에 컬럼 추가)
ALTER TABLE `food`
    ADD COLUMN `external_food_id`    VARCHAR(20)  NOT NULL COMMENT 'CSV food_id (F001)' AFTER `content_id`,
    ADD COLUMN `name_romanized`      VARCHAR(100) NULL COMMENT '로마자 표기 (발음 안내용)' AFTER `name`,
    ADD COLUMN `category_code`       VARCHAR(20)  NOT NULL AFTER `name_romanized`,
    ADD COLUMN `spice_level`         INT          NULL COMMENT '0 안 매움 ~ 3 아주 매움' AFTER `category_code`,
    ADD COLUMN `is_vegetarian`       BOOLEAN      NOT NULL DEFAULT FALSE COMMENT '채식 가능 (달걀·유제품 허용)',
    ADD COLUMN `contains_pork`       BOOLEAN      NOT NULL DEFAULT FALSE,
    ADD COLUMN `contains_beef`       BOOLEAN      NOT NULL DEFAULT FALSE,
    ADD COLUMN `contains_seafood`    BOOLEAN      NOT NULL DEFAULT FALSE,
    ADD COLUMN `serving_size_g`      INT          NULL COMMENT '영양성분 기준 1인분 중량 (식약처 영양성분 DB)',
    ADD COLUMN `calories_kcal`       DECIMAL(7,1) NULL,
    ADD COLUMN `carbohydrate_g`      DECIMAL(7,1) NULL,
    ADD COLUMN `protein_g`           DECIMAL(7,1) NULL,
    ADD COLUMN `fat_g`               DECIMAL(7,1) NULL,
    ADD COLUMN `sodium_mg`           DECIMAL(7,1) NULL,
    ADD COLUMN `image_url`           VARCHAR(500) NULL,
    ADD COLUMN `image_author`        VARCHAR(255) NULL COMMENT '사진 작성자 (화면에 출처 표시)',
    ADD COLUMN `image_license`       VARCHAR(100) NULL,
    ADD COLUMN `image_source_url`    VARCHAR(500) NULL,
    ADD COLUMN `wikidata_id`         VARCHAR(20)  NULL,
    ADD COLUMN `wikipedia_languages` INT          NOT NULL DEFAULT 0 COMMENT '위키백과 언어판 수 (인기순 정렬 기준)',
    ADD UNIQUE KEY `UQ_food_external_food_id` (`external_food_id`),
    ADD CONSTRAINT `FK_food_category` FOREIGN KEY (`category_code`) REFERENCES `food_category`(`code`);

-- 4. 음식 소개 글 (언어별 1행, ko 포함. 이름·한두 문장 소개는 content_translation 의 title·description)
CREATE TABLE `food_translation` (
    `content_id`  INT        NOT NULL,
    `language`    VARCHAR(5) NOT NULL,
    `ingredients` TEXT       NULL COMMENT '주재료',
    `taste`       TEXT       NULL COMMENT '맛·식감',
    `how_to_eat`  TEXT       NULL COMMENT '먹는 법·곁들임',
    PRIMARY KEY (`content_id`, `language`),
    CONSTRAINT `FK_food_translation_food`
        FOREIGN KEY (`content_id`) REFERENCES `food`(`content_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 5. 조리식품 레시피 (식품안전나라 COOKRCP01, 한국어만). 대표 음식에 연결되지 않은 레시피는 food_content_id 가 NULL
CREATE TABLE `recipe` (
    `recipe_id`          INT          NOT NULL AUTO_INCREMENT,
    `external_recipe_id` VARCHAR(20)  NOT NULL COMMENT 'COOKRCP01 RCP_SEQ',
    `food_content_id`    INT          NULL,
    `name`               VARCHAR(200) NOT NULL,
    `dish_type`          VARCHAR(20)  NULL COMMENT '반찬, 일품, 후식, 밥, 국&찌개, 기타',
    `cooking_method`     VARCHAR(20)  NULL COMMENT '끓이기, 굽기, 볶기, 찌기, 튀기기, 기타',
    `ingredients`        TEXT         NULL,
    `tip`                TEXT         NULL COMMENT '저감 조리 팁',
    `hash_tag`           VARCHAR(100) NULL,
    `serving_size_g`     DECIMAL(7,1) NULL,
    `calories_kcal`      DECIMAL(7,1) NULL,
    `carbohydrate_g`     DECIMAL(7,1) NULL,
    `protein_g`          DECIMAL(7,1) NULL,
    `fat_g`              DECIMAL(7,1) NULL,
    `sodium_mg`          DECIMAL(7,1) NULL,
    `image_url`          VARCHAR(500) NULL,
    PRIMARY KEY (`recipe_id`),
    UNIQUE KEY `UQ_recipe_external_recipe_id` (`external_recipe_id`),
    INDEX `IX_recipe_food_content_id` (`food_content_id`),
    CONSTRAINT `FK_recipe_food`
        FOREIGN KEY (`food_content_id`) REFERENCES `food`(`content_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `recipe_step` (
    `recipe_id`   INT          NOT NULL,
    `step_order`  INT          NOT NULL,
    `description` TEXT         NOT NULL,
    `image_url`   VARCHAR(500) NULL,
    PRIMARY KEY (`recipe_id`, `step_order`),
    CONSTRAINT `FK_recipe_step_recipe`
        FOREIGN KEY (`recipe_id`) REFERENCES `recipe`(`recipe_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
