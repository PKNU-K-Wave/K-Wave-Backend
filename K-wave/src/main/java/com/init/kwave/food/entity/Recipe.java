package com.init.kwave.food.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 조리식품 레시피 (식품안전나라 COOKRCP01 → K-Wave-Data k_recipe.csv, 한국어만). 대표 음식에 연결되지 않으면 food 가 null
@Entity
@Table(name = "recipe")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Recipe {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "recipe_id")
    private Integer recipeId;

    @Column(name = "external_recipe_id", nullable = false, unique = true, length = 20)
    private String externalRecipeId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "food_content_id")
    private Food food;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "dish_type", length = 20)
    private String dishType;

    @Column(name = "cooking_method", length = 20)
    private String cookingMethod;

    @Column(name = "ingredients", columnDefinition = "TEXT")
    private String ingredients;

    @Column(name = "tip", columnDefinition = "TEXT")
    private String tip;

    @Column(name = "hash_tag", length = 100)
    private String hashTag;

    @Column(name = "serving_size_g", precision = 7, scale = 1)
    private BigDecimal servingSizeG;

    @Column(name = "calories_kcal", precision = 7, scale = 1)
    private BigDecimal caloriesKcal;

    @Column(name = "carbohydrate_g", precision = 7, scale = 1)
    private BigDecimal carbohydrateG;

    @Column(name = "protein_g", precision = 7, scale = 1)
    private BigDecimal proteinG;

    @Column(name = "fat_g", precision = 7, scale = 1)
    private BigDecimal fatG;

    @Column(name = "sodium_mg", precision = 7, scale = 1)
    private BigDecimal sodiumMg;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @OneToMany(mappedBy = "recipe", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("stepOrder ASC")
    private List<RecipeStep> steps = new ArrayList<>();

    @Builder
    private Recipe(String externalRecipeId, Details details) {
        this.externalRecipeId = externalRecipeId;
        update(details);
    }

    // k_recipe.csv 한 행으로 레시피 정보를 덮어쓴다 (재적재해도 결과가 같다)
    public void update(Details details) {
        this.food = details.food();
        this.name = details.name();
        this.dishType = details.dishType();
        this.cookingMethod = details.cookingMethod();
        this.ingredients = details.ingredients();
        this.tip = details.tip();
        this.hashTag = details.hashTag();
        this.servingSizeG = details.servingSizeG();
        this.caloriesKcal = details.caloriesKcal();
        this.carbohydrateG = details.carbohydrateG();
        this.proteinG = details.proteinG();
        this.fatG = details.fatG();
        this.sodiumMg = details.sodiumMg();
        this.imageUrl = details.imageUrl();
    }

    // 조리 단계를 CSV 내용과 같게 맞춘다 (k_recipe_step.csv 재적재).
    // 같은 순서의 단계는 내용만 바꾼다. 지우고 다시 넣으면 같은 기본키의 삽입이 삭제보다 먼저 실행돼 충돌한다
    public void replaceSteps(List<RecipeStep.Content> contents) {
        Map<Integer, RecipeStep.Content> byOrder = new HashMap<>();
        contents.forEach(c -> byOrder.put(c.stepOrder(), c));
        steps.removeIf(step -> !byOrder.containsKey(step.getStepOrder()));
        for (RecipeStep step : steps) {
            RecipeStep.Content content = byOrder.remove(step.getStepOrder());
            step.changeText(content.description(), content.imageUrl());
        }
        byOrder.values().forEach(c -> steps.add(new RecipeStep(this, c.stepOrder(), c.description(), c.imageUrl())));
    }

    // CSV 에서 읽은 레시피 정보 (외부 ID 를 뺀 나머지)
    public record Details(
            Food food,
            String name,
            String dishType,
            String cookingMethod,
            String ingredients,
            String tip,
            String hashTag,
            BigDecimal servingSizeG,
            BigDecimal caloriesKcal,
            BigDecimal carbohydrateG,
            BigDecimal proteinG,
            BigDecimal fatG,
            BigDecimal sodiumMg,
            String imageUrl
    ) {
    }
}
