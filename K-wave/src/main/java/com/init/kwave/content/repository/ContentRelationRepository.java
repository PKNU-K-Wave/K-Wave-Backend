package com.init.kwave.content.repository;

import com.init.kwave.content.entity.ContentRelation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ContentRelationRepository extends JpaRepository<ContentRelation, Integer> {

    @Query("""
            SELECT r FROM ContentRelation r
            WHERE r.sourceContentId = :contentId OR r.targetContentId = :contentId
            """)
    List<ContentRelation> findAllByContentId(@Param("contentId") Integer contentId);

    // 여러 contentId 의 연관관계를 한 번에 조회한다 (배치 조회로 N+1 방지)
    @Query("""
            SELECT r FROM ContentRelation r
            WHERE r.sourceContentId IN :contentIds OR r.targetContentId IN :contentIds
            """)
    List<ContentRelation> findAllByContentIdIn(@Param("contentIds") List<Integer> contentIds);

    // contentIds 중 출발점으로 연관관계가 있는 contentId (엔티티 대신 ID 만, 연관 여부만 필요할 때)
    @Query("SELECT DISTINCT r.sourceContentId FROM ContentRelation r WHERE r.sourceContentId IN :contentIds")
    List<Integer> findSourceContentIdsIn(@Param("contentIds") Collection<Integer> contentIds);

    // contentIds 중 도착점으로 연관관계가 있는 contentId
    @Query("SELECT DISTINCT r.targetContentId FROM ContentRelation r WHERE r.targetContentId IN :contentIds")
    List<Integer> findTargetContentIdsIn(@Param("contentIds") Collection<Integer> contentIds);

    // 이 곡이 OST 로 연결된 영상의 contentId (영상 → 곡 OST_OF 관계를 거꾸로). 챗봇 AI 엔진의 곡 상세에서 씀
    @Query("SELECT r.sourceContentId FROM ContentRelation r WHERE r.targetContentId = :songContentId AND r.relationType = 'OST_OF'")
    List<Integer> findOstVideoContentIds(@Param("songContentId") Integer songContentId);

    // 특정 관계 타입의 전체 연관관계를 조회한다 (재적재 시 기존 쌍 확인용)
    List<ContentRelation> findByRelationType(String relationType);
}
