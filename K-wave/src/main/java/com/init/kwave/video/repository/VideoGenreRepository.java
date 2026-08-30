package com.init.kwave.video.repository;

import com.init.kwave.video.entity.VideoGenre;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

// 2. 중간 매핑 테이블 저장을 위한 레포지토리
public interface VideoGenreRepository extends JpaRepository<VideoGenre, VideoGenre.PK> {

    // 장르명으로 해당 장르를 가진 video 의 contentId 목록을 조회한다 (genre 필터용)
    @Query("""
            SELECT vg.contentId FROM VideoGenre vg
            WHERE vg.genreId = (SELECT g.genreId FROM Genre g WHERE g.name = :genreName)
            """)
    List<Integer> findContentIdsByGenreName(@Param("genreName") String genreName);
}
