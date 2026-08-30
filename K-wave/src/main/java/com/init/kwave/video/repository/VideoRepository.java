package com.init.kwave.video.repository;

import com.init.kwave.video.entity.Video;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VideoRepository extends JpaRepository<Video, Integer> {

    // content, subcategory 를 함께 조인해 type 접근 시 N+1 을 막는다 (to-one 이라 페이지네이션 안전)
    @Override
    @EntityGraph(attributePaths = {"content", "content.subcategory"})
    Page<Video> findAll(Pageable pageable);

    // 타입(MOVIE/DRAMA) 필터 + 페이지네이션
    @EntityGraph(attributePaths = {"content", "content.subcategory"})
    Page<Video> findByContentSubcategoryCode(String code, Pageable pageable);

    // genre 필터로 좁힌 contentId 목록 + 페이지네이션
    @EntityGraph(attributePaths = {"content", "content.subcategory"})
    Page<Video> findByContentIdIn(List<Integer> contentIds, Pageable pageable);

    // 타입 + genre 동시 필터 + 페이지네이션
    @EntityGraph(attributePaths = {"content", "content.subcategory"})
    Page<Video> findByContentIdInAndContentSubcategoryCode(
            List<Integer> contentIds, String code, Pageable pageable);
}
