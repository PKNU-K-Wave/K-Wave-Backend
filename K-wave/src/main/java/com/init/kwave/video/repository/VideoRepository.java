package com.init.kwave.video.repository;

import com.init.kwave.common.response.YearCountRow;
import com.init.kwave.video.entity.Video;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface VideoRepository extends JpaRepository<Video, Integer>, JpaSpecificationExecutor<Video> {

    // 전체 조회에도 content·subcategory 를 함께 로드한다 (추천 등 비페이지 조회의 N+1 방지)
    @Override
    @EntityGraph(attributePaths = {"content", "content.subcategory"})
    List<Video> findAll();

    // 조건(Specification) 조합 + 페이지네이션. content, subcategory 를 함께 조인해 N+1 을 막는다
    @Override
    @EntityGraph(attributePaths = {"content", "content.subcategory"})
    Page<Video> findAll(Specification<Video> spec, Pageable pageable);

    // 여러 contentId 의 video 를 content·subcategory 와 함께 한 번에 조회한다 (필모그래피용)
    @EntityGraph(attributePaths = {"content", "content.subcategory"})
    List<Video> findByContentIdIn(List<Integer> contentIds);

    // 카테고리 추천 후보용 영상 전체 (필요한 컬럼만, contentId 순)
    @Query("""
            SELECT new com.init.kwave.video.repository.VideoRecommendationRow(
                v.contentId, v.title, v.director, sc.code, v.voteAverage, v.voteCount)
            FROM Video v JOIN v.content c JOIN c.subcategory sc
            ORDER BY v.contentId
            """)
    List<VideoRecommendationRow> findAllRecommendationRows();

    // 공개 연도별 영상 수 (공개일 없는 영상과 excludedIds 는 빼고, 연도 오름차순). excludedIds 는 비어 있으면 안 된다
    @Query("""
            SELECT YEAR(v.releaseDate) AS releaseYear, COUNT(v) AS total
            FROM Video v
            WHERE v.releaseDate IS NOT NULL AND v.contentId NOT IN :excludedIds
            GROUP BY YEAR(v.releaseDate)
            ORDER BY YEAR(v.releaseDate)
            """)
    List<YearCountRow> countByReleaseYearExcluding(@Param("excludedIds") List<Integer> excludedIds);
}
