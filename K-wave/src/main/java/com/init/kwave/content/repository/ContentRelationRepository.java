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
}
