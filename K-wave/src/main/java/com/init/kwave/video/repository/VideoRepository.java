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

    // 전체 조회에도 content·subcategory 를 함께 로드한다 (추천 등 비페이지 조회의 N+1 방지)
    @Override
    @EntityGraph(attributePaths = {"content", "content.subcategory"})
    List<Video> findAll();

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

    // 랭킹: 최소 투표수 이상 상위 N건 (정렬·limit 은 Pageable 이 담당)
    @EntityGraph(attributePaths = {"content", "content.subcategory"})
    List<Video> findByVoteCountGreaterThanEqual(Integer minVoteCount, Pageable pageable);

    // 랭킹 + 타입 필터
    @EntityGraph(attributePaths = {"content", "content.subcategory"})
    List<Video> findByVoteCountGreaterThanEqualAndContentSubcategoryCode(
            Integer minVoteCount, String code, Pageable pageable);

    // 여러 contentId 의 video 를 content·subcategory 와 함께 한 번에 조회한다 (필모그래피용)
    @EntityGraph(attributePaths = {"content", "content.subcategory"})
    List<Video> findByContentIdIn(List<Integer> contentIds);
}
