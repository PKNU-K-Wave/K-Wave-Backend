-- 장르 공통 코드와 다국어 이름. 영화·드라마가 같은 개념을 다른 이름으로 부르는 문제(액션 / 액션/모험)를 코드로 묶는다.
CREATE TABLE `genre_code` (
    `code`       VARCHAR(30) NOT NULL COMMENT '공통 장르 코드 (ACTION, ROMANCE ...)',
    `sort_order` INT NOT NULL COMMENT '장르 목록 표시 순서',
    `name_ko`    VARCHAR(50) NOT NULL,
    `name_en`    VARCHAR(50) NOT NULL,
    `name_zh`    VARCHAR(50) NOT NULL,
    `name_ja`    VARCHAR(50) NOT NULL,
    PRIMARY KEY (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 원본 장르 이름(CSV) → 공통 코드. 장르 행은 CSV 적재 때 생기므로 ID 가 아니라 이름으로 연결한다.
-- 한 원본 이름이 여러 코드에 연결될 수 있다 (액션/모험 → ACTION, ADVENTURE).
CREATE TABLE `genre_code_map` (
    `genre_name` VARCHAR(50) NOT NULL COMMENT 'genre.name 과 같은 값',
    `code`       VARCHAR(30) NOT NULL,
    PRIMARY KEY (`genre_name`, `code`),
    INDEX `IX_genre_code_map_code` (`code`),
    CONSTRAINT `FK_genre_code_map_code`
        FOREIGN KEY (`code`) REFERENCES `genre_code`(`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `genre_code` (`code`, `sort_order`, `name_ko`, `name_en`, `name_zh`, `name_ja`) VALUES
    ('DRAMA',       1,  '드라마',     'Drama',       '剧情',   'ドラマ'),
    ('COMEDY',      2,  '코미디',     'Comedy',      '喜剧',   'コメディ'),
    ('ROMANCE',     3,  '로맨스',     'Romance',     '爱情',   'ロマンス'),
    ('ACTION',      4,  '액션',       'Action',      '动作',   'アクション'),
    ('THRILLER',    5,  '스릴러',     'Thriller',    '惊悚',   'スリラー'),
    ('CRIME',       6,  '범죄',       'Crime',       '犯罪',   '犯罪'),
    ('MYSTERY',     7,  '미스터리',   'Mystery',     '悬疑',   'ミステリー'),
    ('FANTASY',     8,  '판타지',     'Fantasy',     '奇幻',   'ファンタジー'),
    ('SF',          9,  'SF',         'Sci-Fi',      '科幻',   'SF'),
    ('HORROR',      10, '공포',       'Horror',      '恐怖',   'ホラー'),
    ('ADVENTURE',   11, '모험',       'Adventure',   '冒险',   'アドベンチャー'),
    ('HISTORY',     12, '역사',       'History',     '历史',   '歴史'),
    ('WAR',         13, '전쟁',       'War',         '战争',   '戦争'),
    ('POLITICS',    14, '정치',       'Politics',    '政治',   '政治'),
    ('FAMILY',      15, '가족',       'Family',      '家庭',   'ファミリー'),
    ('ANIMATION',   16, '애니메이션', 'Animation',   '动画',   'アニメーション'),
    ('MUSIC',       17, '음악',       'Music',       '音乐',   '音楽'),
    ('DOCUMENTARY', 18, '다큐멘터리', 'Documentary', '纪录片', 'ドキュメンタリー'),
    ('KIDS',        19, '키즈',       'Kids',        '儿童',   'キッズ'),
    ('DAILY_DRAMA', 20, '일일드라마', 'Daily Drama', '日播剧', '連続ドラマ'),
    ('WESTERN',     21, '서부',       'Western',     '西部',   '西部劇');

INSERT INTO `genre_code_map` (`genre_name`, `code`) VALUES
    ('드라마', 'DRAMA'),
    ('코미디', 'COMEDY'),
    ('로맨스', 'ROMANCE'),
    ('액션', 'ACTION'),
    ('액션/모험', 'ACTION'),
    ('액션/모험', 'ADVENTURE'),
    ('스릴러', 'THRILLER'),
    ('범죄', 'CRIME'),
    ('미스터리', 'MYSTERY'),
    ('판타지', 'FANTASY'),
    ('SF', 'SF'),
    ('SF/판타지', 'SF'),
    ('SF/판타지', 'FANTASY'),
    ('공포', 'HORROR'),
    ('모험', 'ADVENTURE'),
    ('역사', 'HISTORY'),
    ('전쟁', 'WAR'),
    ('전쟁/정치', 'WAR'),
    ('전쟁/정치', 'POLITICS'),
    ('가족', 'FAMILY'),
    ('애니메이션', 'ANIMATION'),
    ('음악', 'MUSIC'),
    ('다큐멘터리', 'DOCUMENTARY'),
    ('키즈', 'KIDS'),
    ('일일드라마', 'DAILY_DRAMA'),
    ('서부', 'WESTERN');
