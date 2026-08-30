package com.init.kwave.video.repository;

import com.init.kwave.video.entity.Genre;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

// 1. Genre 존재 여부 및 조회를 위한 레포지토리
public interface GenreRepository extends JpaRepository<Genre, Integer> {
    Optional<Genre> findByName(String name);

    @Query("""
            SELECT g FROM Genre g
            WHERE g.genreId IN (
                SELECT vg.genreId FROM VideoGenre vg WHERE vg.contentId = :contentId
            )
            ORDER BY g.name
            """)
    List<Genre> findAllByContentId(@Param("contentId") Integer contentId);

    // 여러 contentId 의 (contentId, 장르명) 쌍을 한 번에 조회한다 (배치 조회로 N+1 방지)
    @Query("""
            SELECT vg.contentId AS contentId, g.name AS genreName
            FROM VideoGenre vg, Genre g
            WHERE vg.genreId = g.genreId AND vg.contentId IN :contentIds
            ORDER BY g.name
            """)
    List<ContentGenre> findAllByContentIdIn(@Param("contentIds") List<Integer> contentIds);

    interface ContentGenre {
        Integer getContentId();
        String getGenreName();
    }
}
