-- 트렌드 페이지 외부 차트 저장본 (Apple Music 한국 인기곡 매일, Netflix 한국 TV Top 10 매주).
-- 서버가 외부에서 받아 저장하고 조회 API 는 저장본만 읽는다. 외부가 실패해도 직전 저장본이 남는다.
-- 우리 DB 에 있는 곡·아티스트·영상이면 연결 ID 를 같이 저장한다 (없으면 NULL, 외부 정보만으로 카드를 만든다)
CREATE TABLE `trend_chart_entry` (
    `trend_chart_entry_id` INT          NOT NULL AUTO_INCREMENT,
    `source`               VARCHAR(20)  NOT NULL COMMENT 'APPLE_MUSIC, NETFLIX_TV',
    `period_date`          DATE         NOT NULL COMMENT 'Apple 은 수집일(KST), Netflix 는 주간 마지막 날(일요일)',
    `rank_no`              INT          NOT NULL COMMENT '1부터',
    `title`                VARCHAR(255) NOT NULL COMMENT '한국어 제목 (없으면 원본 제목)',
    `title_en`             VARCHAR(255) NULL,
    `title_ja`             VARCHAR(255) NULL,
    `title_zh`             VARCHAR(255) NULL,
    `subtitle`             VARCHAR(255) NULL COMMENT 'Apple 은 아티스트명, Netflix 는 시즌 (예: Season 2)',
    `image_url`            VARCHAR(500) NULL,
    `external_url`         VARCHAR(500) NULL,
    `external_id`          VARCHAR(50)  NULL COMMENT 'Apple 곡 ID(iTunes track id), Netflix 는 TMDB TV ID',
    `weeks_in_top10`       INT          NULL COMMENT 'Netflix 누적 순위권 주 수',
    `is_korean`            TINYINT(1)   NULL COMMENT 'Netflix 작품 제작 국가에 KR 포함 여부 (TMDB 로 못 찾으면 NULL)',
    `content_id`           INT          NULL COMMENT '연결된 영상 content_id (Netflix)',
    `song_id`              INT          NULL COMMENT '연결된 곡 (Apple)',
    `artist_id`            INT          NULL COMMENT '연결된 아티스트 (Apple)',
    `fetched_at`           DATETIME     NOT NULL,
    PRIMARY KEY (`trend_chart_entry_id`),
    UNIQUE KEY `UQ_trend_chart_entry_period_rank` (`source`, `period_date`, `rank_no`),
    KEY `IDX_trend_chart_entry_source_period` (`source`, `period_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
