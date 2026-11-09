package com.init.kwave.food.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

// 레시피 조리 단계 (k_recipe_step.csv). 레시피를 통해서만 만들고 지운다
@Entity
@Table(name = "recipe_step")
@IdClass(RecipeStep.PK.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecipeStep {

    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PK implements Serializable {
        private Integer recipe;
        private Integer stepOrder;
    }

    @Id
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipe_id")
    private Recipe recipe;

    @Id
    @Column(name = "step_order")
    private Integer stepOrder;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    RecipeStep(Recipe recipe, Integer stepOrder, String description, String imageUrl) {
        this.recipe = recipe;
        this.stepOrder = stepOrder;
        this.description = description;
        this.imageUrl = imageUrl;
    }

    void changeText(String description, String imageUrl) {
        this.description = description;
        this.imageUrl = imageUrl;
    }

    // CSV 에서 읽은 단계 한 줄
    public record Content(Integer stepOrder, String description, String imageUrl) {
    }
}
