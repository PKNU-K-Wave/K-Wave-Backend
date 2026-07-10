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
}
