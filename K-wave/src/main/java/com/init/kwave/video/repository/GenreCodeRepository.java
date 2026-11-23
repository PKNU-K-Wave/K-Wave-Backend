package com.init.kwave.video.repository;

import com.init.kwave.video.entity.GenreCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface GenreCodeRepository extends JpaRepository<GenreCode, String> {

    // 어느 언어든 장르 이름이 같은 공통 코드 (대소문자 무시: DB 콜레이션)
    @Query("""
            SELECT g.code FROM GenreCode g
            WHERE g.nameKo = :name OR g.nameEn = :name OR g.nameZh = :name OR g.nameJa = :name
            """)
    List<String> findCodesByAnyName(@Param("name") String name);

    // 공통 코드들에 연결된 원본 장르 이름
    @Query(value = "SELECT m.genre_name FROM genre_code_map m WHERE m.code IN (:codes)", nativeQuery = true)
    List<String> findGenreNamesByCodes(@Param("codes") Collection<String> codes);

    // 공통 코드별 영상 수 (type 이 null 이면 영화·드라마 전체)
    @Query(value = """
            SELECT m.code AS code, COUNT(DISTINCT vg.content_id) AS count
            FROM genre_code_map m
            JOIN genre g ON g.name = m.genre_name
            JOIN video_genre vg ON vg.genre_id = g.genre_id
            JOIN content c ON c.content_id = vg.content_id
            JOIN subcategory s ON s.subcategory_id = c.subcategory_id
            WHERE (:type IS NULL OR s.code = :type)
            GROUP BY m.code
            """, nativeQuery = true)
    List<GenreCountRow> countVideosByCode(@Param("type") String type);

    // 원본 장르 이름별 공통 장르 코드 (SF/판타지 처럼 코드가 둘이면 두 행), 코드 표시 순서대로
    @Query(value = """
            SELECT m.genre_name AS genreName, m.code AS code
            FROM genre_code_map m
            JOIN genre_code c ON c.code = m.code
            ORDER BY c.sort_order
            """, nativeQuery = true)
    List<GenreNameCodeRow> findGenreNameCodes();

    // 영상 여러 건의 공통 장르 코드
    @Query(value = """
            SELECT DISTINCT vg.content_id AS contentId, m.code AS code
            FROM video_genre vg
            JOIN genre g ON g.genre_id = vg.genre_id
            JOIN genre_code_map m ON m.genre_name = g.name
            WHERE vg.content_id IN (:contentIds)
            """, nativeQuery = true)
    List<ContentGenreCodeRow> findCodesByContentIds(@Param("contentIds") Collection<Integer> contentIds);
}
