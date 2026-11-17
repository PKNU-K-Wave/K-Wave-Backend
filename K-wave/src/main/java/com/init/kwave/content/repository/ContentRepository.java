package com.init.kwave.content.repository;

import com.init.kwave.content.entity.Content;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ContentRepository extends JpaRepository<Content, Integer> {

    List<Content> findBySubcategory_SubcategoryId(Integer subcategoryId);

    Optional<Content> findByTmdbId(Long tmdbId);

    // TMDB ID 와 세부유형(DRAMA 등)이 모두 맞는 content_id. TMDB 는 영화·TV ID 번호가 겹칠 수 있다
    @Query("select c.contentId from Content c where c.tmdbId = :tmdbId and c.subcategory.code = :code")
    Optional<Integer> findContentIdByTmdbIdAndSubcategoryCode(@Param("tmdbId") Long tmdbId, @Param("code") String code);

    // 번역이 없는 콘텐츠의 원래 제목을 도메인 테이블(영상·곡·아티스트)에서 찾는다
    @Query(value = """
            SELECT COALESCE(
                (SELECT v.title FROM video v WHERE v.content_id = :contentId),
                (SELECT s.title FROM song s WHERE s.content_id = :contentId LIMIT 1),
                (SELECT a.name FROM artist a WHERE a.content_id = :contentId LIMIT 1))
            """, nativeQuery = true)
    Optional<String> findOriginalTitle(@Param("contentId") Integer contentId);
}
