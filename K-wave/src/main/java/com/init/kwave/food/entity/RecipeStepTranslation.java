package com.init.kwave.food.entity;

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

// 조리 단계 설명 번역 (k_recipe_step_translation.csv, en/ja/zh). 레시피 번호 + 단계 순번으로 원문 단계와 이어진다
@Entity
@Table(name = "recipe_step_translation")
@IdClass(RecipeStepTranslation.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecipeStepTranslation {

    @Id
    @Column(name = "recipe_id")
    private Integer recipeId;

    @Id
    @Column(name = "step_order")
    private Integer stepOrder;

    @Id
    @Column(name = "language", length = 5)
    private String language;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    public RecipeStepTranslation(Integer recipeId, Integer stepOrder, String language, String description) {
        this.recipeId = recipeId;
        this.stepOrder = stepOrder;
        this.language = language;
        this.description = description;
    }

    public void update(String description) {
        this.description = description;
    }

    @NoArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private Integer recipeId;
        private Integer stepOrder;
        private String language;

        public Key(Integer recipeId, Integer stepOrder, String language) {
            this.recipeId = recipeId;
            this.stepOrder = stepOrder;
            this.language = language;
        }
    }
}
