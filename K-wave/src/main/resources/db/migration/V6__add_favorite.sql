-- 사용자 찜(즐겨찾기). content 가 영상/곡/아티스트(추후 음식)를 묶는 공용 허브라서
-- content_id 하나로 어떤 도메인이든 찜할 수 있게 한다. 도메인별로 테이블을 나누지 않는다.
CREATE TABLE `favorite` (
    `user_id`    INT NOT NULL,
    `content_id` INT NOT NULL,
    `created_at` DATETIME NOT NULL,
    PRIMARY KEY (`user_id`, `content_id`),
    CONSTRAINT `FK_favorite_user` FOREIGN KEY (`user_id`) REFERENCES `app_user`(`user_id`),
    CONSTRAINT `FK_favorite_content` FOREIGN KEY (`content_id`) REFERENCES `content`(`content_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
