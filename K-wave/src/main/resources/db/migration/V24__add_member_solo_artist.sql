-- 그룹 멤버와 그 멤버의 솔로 아티스트 연결 (K-Wave-Data K-Pop/k_music_member.csv 의 solo_artist_id)
-- 현아(원더걸스·포미닛)처럼 그룹이 여러 개면 멤버 행마다 같은 솔로 아티스트를 가리킨다.
-- 솔로 아티스트가 지워지면 연결만 끊는다

ALTER TABLE `member`
    ADD COLUMN `solo_artist_id` INT NULL COMMENT '이 멤버의 솔로 아티스트' AFTER `artist_id`,
    ADD CONSTRAINT `FK_member_solo_artist`
        FOREIGN KEY (`solo_artist_id`) REFERENCES `artist` (`artist_id`) ON DELETE SET NULL;
