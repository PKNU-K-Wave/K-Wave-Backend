package com.init.kwave.content.repository;

import com.init.kwave.content.entity.ContentRelation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    // 특정 관계 타입의 전체 연관관계를 조회한다 (재적재 시 기존 쌍 확인용)
    List<ContentRelation> findByRelationType(String relationType);
}
