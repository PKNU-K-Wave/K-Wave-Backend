package com.init.kwave.foodscene.repository;

import com.init.kwave.foodscene.entity.FoodScene;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface FoodSceneRepository extends JpaRepository<FoodScene, Integer> {

    // 영상들에 나온 음식 장면 (영상 → 음식 FOOD_IN 연결 중 장면 설명이 있는 것)
    @Query("""
            SELECT new com.init.kwave.foodscene.repository.FoodSceneRow(
                r.relationId, r.sourceContentId, r.targetContentId, s.scene, s.sourceUrl)
            FROM ContentRelation r, FoodScene s
            WHERE s.relationId = r.relationId AND r.relationType = 'FOOD_IN' AND r.sourceContentId IN :videoContentIds
            ORDER BY r.relationId
            """)
    List<FoodSceneRow> findByVideoContentIdIn(@Param("videoContentIds") Collection<Integer> videoContentIds);

    // 장면 설명이 있는 모든 영상 → 음식 연결 (채팅에서 질문 속 작품·음식 이름을 찾을 때 쓴다, 수십 건 규모)
    @Query("""
            SELECT new com.init.kwave.foodscene.repository.FoodSceneRow(
                r.relationId, r.sourceContentId, r.targetContentId, s.scene, s.sourceUrl)
            FROM ContentRelation r, FoodScene s
            WHERE s.relationId = r.relationId AND r.relationType = 'FOOD_IN'
            ORDER BY r.relationId
            """)
    List<FoodSceneRow> findAllRows();

    // 음식들이 나온 작품 장면
    @Query("""
            SELECT new com.init.kwave.foodscene.repository.FoodSceneRow(
                r.relationId, r.sourceContentId, r.targetContentId, s.scene, s.sourceUrl)
            FROM ContentRelation r, FoodScene s
            WHERE s.relationId = r.relationId AND r.relationType = 'FOOD_IN' AND r.targetContentId IN :foodContentIds
            ORDER BY r.relationId
            """)
    List<FoodSceneRow> findByFoodContentIdIn(@Param("foodContentIds") Collection<Integer> foodContentIds);
}
