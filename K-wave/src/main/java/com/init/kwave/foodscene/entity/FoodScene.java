package com.init.kwave.foodscene.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 작품 속 음식 장면 (k_video_food.csv). 영상 → 음식 연결은 content_relations(FOOD_IN)이고,
// 이 테이블은 그 연결 하나에 장면 설명(한국어 원문)과 출처를 붙인다
@Entity
@Table(name = "food_scene")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FoodScene {

    @Id
    @Column(name = "relation_id")
    private Integer relationId;

    @Column(name = "scene", nullable = false, length = 300)
    private String scene;

    @Column(name = "source_url", length = 500)
    private String sourceUrl;

    public FoodScene(Integer relationId, String scene, String sourceUrl) {
        this.relationId = relationId;
        update(scene, sourceUrl);
    }

    public void update(String scene, String sourceUrl) {
        this.scene = scene;
        this.sourceUrl = sourceUrl;
    }
}
