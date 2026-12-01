package com.init.kwave.search.repository;

import com.init.kwave.common.util.LikePatterns;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;

import java.util.List;

// 아티스트/노래/영상을 하나의 결과로 묶는 통합 검색 쿼리.
// UNION + 랭킹(match_rank) 계산이 필요해 JPQL 파생 쿼리로 표현할 수 없어 EntityManager 로 네이티브 SQL을 직접 실행한다.
// (이 프로젝트에서 네이티브 쿼리를 쓰는 첫 사례)
@Repository
public class SearchQueryRepository {

    // 각 도메인 분기의 FROM/WHERE(검색 대상 판정 부분).
    // 데이터 쿼리와 개수 쿼리가 이 부분을 공유해 검색 조건이 항상 일치하도록 한다.
    // 원본 컬럼(name/title) LIKE 또는 해당 content 의 번역 제목 중 하나라도 검색어를 포함하면 대상이 된다.
    // LIKE 에는 % _ \ 를 이스케이프한 :likeQ 를, 정확 일치(=) 비교에는 원래 검색어 :q 를 쓴다.
    private static final String ARTIST_SOURCE = """
            FROM artist a
            WHERE a.name LIKE CONCAT('%', :likeQ, '%')
               OR EXISTS (
                    SELECT 1 FROM content_translation ct
                    WHERE ct.content_id = a.content_id AND ct.title LIKE CONCAT('%', :likeQ, '%')
               )
            """;

    private static final String SONG_SOURCE = """
            FROM song s
            JOIN artist ar ON ar.artist_id = s.artist_id
            WHERE s.title LIKE CONCAT('%', :likeQ, '%')
               OR EXISTS (
                    SELECT 1 FROM content_translation ct
                    WHERE ct.content_id = s.content_id AND ct.title LIKE CONCAT('%', :likeQ, '%')
               )
            """;

    private static final String VIDEO_SOURCE = """
            FROM video v
            JOIN content c ON c.content_id = v.content_id
            JOIN subcategory sc ON sc.subcategory_id = c.subcategory_id
            WHERE v.title LIKE CONCAT('%', :likeQ, '%')
               OR EXISTS (
                    SELECT 1 FROM content_translation ct
                    WHERE ct.content_id = v.content_id AND ct.title LIKE CONCAT('%', :likeQ, '%')
               )
            """;

    // 음식은 한국어 이름·로마자 이름·번역 이름 중 하나라도 검색어를 포함하면 대상이 된다 (type=FOOD 일 때만 검색한다)
    private static final String FOOD_SOURCE = """
            FROM food f
            JOIN food_category fc ON fc.code = f.category_code
            WHERE f.name LIKE CONCAT('%', :likeQ, '%')
               OR f.name_romanized LIKE CONCAT('%', :likeQ, '%')
               OR EXISTS (
                    SELECT 1 FROM content_translation ct
                    WHERE ct.content_id = f.content_id AND ct.title LIKE CONCAT('%', :likeQ, '%')
               )
            """;

    // 검색어와 정확히 같으면 1, 시작하면 2, 포함하면 3, 그 외(번역만 일치 등)는 4 로 랭킹을 매긴다.
    // 원본 컬럼과 해당 content 의 모든 번역 제목 중 가장 좋은(가장 낮은) 랭킹을 최종 match_rank 로 사용한다.
    // 표시용 title 은 요청 언어 -> ko -> 원본 컬럼 순으로 폴백한다 (기존 VideoService 폴백 패턴과 동일).
    private static final String ARTIST_SELECT = """
            SELECT
                'ARTIST' AS result_type,
                CAST(NULL AS CHAR) AS subtype,
                a.artist_id AS domain_id,
                a.content_id AS content_id,
                COALESCE(
                    (SELECT title FROM content_translation WHERE content_id = a.content_id AND language = :lang),
                    (SELECT title FROM content_translation WHERE content_id = a.content_id AND language = 'ko'),
                    a.name
                ) AS title,
                a.fandom_name AS subtitle,
                a.rep_img_url AS image_url,
                LEAST(
                    CASE WHEN a.name = :q THEN 1
                         WHEN a.name LIKE CONCAT(:likeQ, '%') THEN 2
                         WHEN a.name LIKE CONCAT('%', :likeQ, '%') THEN 3
                         ELSE 4 END,
                    COALESCE((
                        SELECT MIN(CASE WHEN ct.title = :q THEN 1
                                        WHEN ct.title LIKE CONCAT(:likeQ, '%') THEN 2
                                        WHEN ct.title LIKE CONCAT('%', :likeQ, '%') THEN 3
                                        ELSE 4 END)
                        FROM content_translation ct
                        WHERE ct.content_id = a.content_id
                    ), 4)
                ) AS match_rank
            """;

    private static final String SONG_SELECT = """
            SELECT
                'SONG' AS result_type,
                CAST(NULL AS CHAR) AS subtype,
                s.song_id AS domain_id,
                s.content_id AS content_id,
                COALESCE(
                    (SELECT title FROM content_translation WHERE content_id = s.content_id AND language = :lang),
                    (SELECT title FROM content_translation WHERE content_id = s.content_id AND language = 'ko'),
                    s.title
                ) AS title,
                COALESCE(
                    (SELECT title FROM content_translation WHERE content_id = ar.content_id AND language = :lang),
                    (SELECT title FROM content_translation WHERE content_id = ar.content_id AND language = 'ko'),
                    ar.name
                ) AS subtitle,
                s.album_img_url AS image_url,
                LEAST(
                    CASE WHEN s.title = :q THEN 1
                         WHEN s.title LIKE CONCAT(:likeQ, '%') THEN 2
                         WHEN s.title LIKE CONCAT('%', :likeQ, '%') THEN 3
                         ELSE 4 END,
                    COALESCE((
                        SELECT MIN(CASE WHEN ct.title = :q THEN 1
                                        WHEN ct.title LIKE CONCAT(:likeQ, '%') THEN 2
                                        WHEN ct.title LIKE CONCAT('%', :likeQ, '%') THEN 3
                                        ELSE 4 END)
                        FROM content_translation ct
                        WHERE ct.content_id = s.content_id
                    ), 4)
                ) AS match_rank
            """;

    // 영상 부제목의 장르 이름: 한국어는 원본 장르 이름, 그 외 언어는 공통 장르 코드의 요청 언어 이름 (코드가 없는 원본 장르는 원문)
    private static final String GENRE_NAME = """
            CASE WHEN :lang = 'ko' OR gc.code IS NULL THEN g.name
                 WHEN :lang = 'ja' THEN gc.name_ja
                 WHEN :lang = 'zh' THEN gc.name_zh
                 ELSE gc.name_en END""";

    private static final String VIDEO_SELECT = """
            SELECT
                'VIDEO' AS result_type,
                sc.code AS subtype,
                v.content_id AS domain_id,
                v.content_id AS content_id,
                COALESCE(
                    (SELECT title FROM content_translation WHERE content_id = v.content_id AND language = :lang),
                    (SELECT title FROM content_translation WHERE content_id = v.content_id AND language = 'ko'),
                    v.title
                ) AS title,
                (
                    SELECT GROUP_CONCAT(DISTINCT {GENRE_NAME} ORDER BY {GENRE_NAME} SEPARATOR ', ')
                    FROM video_genre vg
                    JOIN genre g ON g.genre_id = vg.genre_id
                    LEFT JOIN genre_code_map m ON m.genre_name = g.name
                    LEFT JOIN genre_code gc ON gc.code = m.code
                    WHERE vg.content_id = v.content_id
                ) AS subtitle,
                v.poster_url AS image_url,
                LEAST(
                    CASE WHEN v.title = :q THEN 1
                         WHEN v.title LIKE CONCAT(:likeQ, '%') THEN 2
                         WHEN v.title LIKE CONCAT('%', :likeQ, '%') THEN 3
                         ELSE 4 END,
                    COALESCE((
                        SELECT MIN(CASE WHEN ct.title = :q THEN 1
                                        WHEN ct.title LIKE CONCAT(:likeQ, '%') THEN 2
                                        WHEN ct.title LIKE CONCAT('%', :likeQ, '%') THEN 3
                                        ELSE 4 END)
                        FROM content_translation ct
                        WHERE ct.content_id = v.content_id
                    ), 4)
                ) AS match_rank
            """.replace("{GENRE_NAME}", GENRE_NAME);

    // 음식 부제목은 요청 언어의 분류 이름 (밥·면·국 ...), 순위는 한국어 이름·로마자 이름·번역 이름 중 가장 좋은 값
    private static final String FOOD_SELECT = """
            SELECT
                'FOOD' AS result_type,
                fc.code AS subtype,
                f.content_id AS domain_id,
                f.content_id AS content_id,
                COALESCE(
                    (SELECT title FROM content_translation WHERE content_id = f.content_id AND language = :lang),
                    (SELECT title FROM content_translation WHERE content_id = f.content_id AND language = 'ko'),
                    f.name
                ) AS title,
                CASE :lang WHEN 'en' THEN fc.name_en WHEN 'zh' THEN fc.name_zh WHEN 'ja' THEN fc.name_ja ELSE fc.name_ko END AS subtitle,
                f.image_url AS image_url,
                LEAST(
                    CASE WHEN f.name = :q THEN 1
                         WHEN f.name LIKE CONCAT(:likeQ, '%') THEN 2
                         WHEN f.name LIKE CONCAT('%', :likeQ, '%') THEN 3
                         ELSE 4 END,
                    CASE WHEN f.name_romanized = :q THEN 1
                         WHEN f.name_romanized LIKE CONCAT(:likeQ, '%') THEN 2
                         WHEN f.name_romanized LIKE CONCAT('%', :likeQ, '%') THEN 3
                         ELSE 4 END,
                    COALESCE((
                        SELECT MIN(CASE WHEN ct.title = :q THEN 1
                                        WHEN ct.title LIKE CONCAT(:likeQ, '%') THEN 2
                                        WHEN ct.title LIKE CONCAT('%', :likeQ, '%') THEN 3
                                        ELSE 4 END)
                        FROM content_translation ct
                        WHERE ct.content_id = f.content_id
                    ), 4)
                ) AS match_rank
            """;

    private static final String SELECT_COLUMNS =
            "result_type, subtype, domain_id, content_id, title, subtitle, image_url";

    @PersistenceContext
    private EntityManager em;

    // 통합 검색 결과를 페이지 단위로 조회한다 (type 이 null 이면 ARTIST/SONG/VIDEO/FOOD 전체 대상).
    public Page<Tuple> search(String q, String lang, String type, Pageable pageable) {
        return search(q, lang, type, pageable, true);
    }

    // includeFood 가 false 면 전체 검색에서 음식을 뺀다 (음식 질문을 따로 처리하는 챗봇용).
    // 개수 쿼리는 랭킹/제목/장르 계산이 빠진 가벼운 UNION 으로 따로 세고,
    // PageableExecutionUtils 로 굳이 셀 필요가 없는 경우(마지막 페이지 등)에는 개수 쿼리를 아예 생략한다.
    @SuppressWarnings("unchecked")
    public Page<Tuple> search(String q, String lang, String type, Pageable pageable, boolean includeFood) {
        String dataSql = "SELECT " + SELECT_COLUMNS + " FROM (" + buildUnion(type, false, includeFood) + ") result "
                + "ORDER BY result.match_rank ASC, result.title ASC, result.result_type ASC, result.domain_id ASC";

        List<Tuple> content = em.createNativeQuery(dataSql, Tuple.class)
                .setParameter("q", q)
                .setParameter("likeQ", LikePatterns.escape(q))
                .setParameter("lang", lang)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList();

        return PageableExecutionUtils.getPage(content, pageable, () -> countTotal(q, type, includeFood));
    }

    private long countTotal(String q, String type, boolean includeFood) {
        String countSql = "SELECT COUNT(*) FROM (" + buildUnion(type, true, includeFood) + ") result";
        return ((Number) em.createNativeQuery(countSql)
                .setParameter("likeQ", LikePatterns.escape(q))
                .getSingleResult()).longValue();
    }

    // type 이 지정되면 해당 도메인만, 아니면 모든 도메인을 UNION ALL 로 묶는다 (includeFood 가 false 면 음식 제외).
    // forCount 가 true 면 랭킹/제목/장르 계산이 빠진 가벼운 분기(SELECT 1 + FROM/WHERE)를 사용한다.
    // (type 값은 SearchService 에서 ARTIST/SONG/VIDEO/FOOD 화이트리스트로 이미 검증된 값만 넘어온다)
    private String buildUnion(String type, boolean forCount, boolean includeFood) {
        String artist = forCount ? "SELECT 1 " + ARTIST_SOURCE : ARTIST_SELECT + ARTIST_SOURCE;
        String song = forCount ? "SELECT 1 " + SONG_SOURCE : SONG_SELECT + SONG_SOURCE;
        String video = forCount ? "SELECT 1 " + VIDEO_SOURCE : VIDEO_SELECT + VIDEO_SOURCE;
        String food = forCount ? "SELECT 1 " + FOOD_SOURCE : FOOD_SELECT + FOOD_SOURCE;

        String all = includeFood ? String.join("\nUNION ALL\n", artist, song, video, food) : String.join("\nUNION ALL\n", artist, song, video);
        if (type == null) {
            return all;
        }
        return switch (type) {
            case "ARTIST" -> artist;
            case "SONG" -> song;
            case "VIDEO" -> video;
            case "FOOD" -> food;
            default -> all;
        };
    }
}
