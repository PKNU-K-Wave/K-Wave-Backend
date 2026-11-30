package com.init.kwave.foodscene.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

// 장면 설명 번역 (k_video_food_translation.csv, en/ja/zh)
@Entity
@Table(name = "food_scene_translation")
@IdClass(FoodSceneTranslation.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FoodSceneTranslation {

    @Id
    @Column(name = "relation_id")
    private Integer relationId;

    @Id
    @Column(name = "language", length = 5)
    private String language;

    @Column(name = "scene", nullable = false, length = 500)
    private String scene;

    // 출처 (machine = Gemini 기계 번역, 사람 검수 전)
    @Column(name = "source", length = 50)
    private String source;

    public FoodSceneTranslation(Integer relationId, String language, String scene, String source) {
        this.relationId = relationId;
        this.language = language;
        update(scene, source);
    }

    public void update(String scene, String source) {
        this.scene = scene;
        this.source = source;
    }

    @NoArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private Integer relationId;
        private String language;

        public Key(Integer relationId, String language) {
            this.relationId = relationId;
            this.language = language;
        }
    }
}
