package com.init.kwave.food.dto;

import com.init.kwave.food.entity.Recipe;
import com.init.kwave.food.entity.RecipeCookingMethod;
import com.init.kwave.food.entity.RecipeDishType;
import com.init.kwave.food.entity.RecipeStep;

import java.math.BigDecimal;
import java.util.List;

// 레시피 상세 (식품안전나라 조리식품 레시피, 한국어만). 출처 표시: 식품의약품안전처
public record RecipeDetailResponse(
        Integer recipeId,
        String name,
        Integer foodId,
        String dishType,
        String cookingMethod,
        String ingredients,
        // 나트륨 등을 줄이는 조리 팁
        String tip,
        String hashTag,
        BigDecimal servingSizeG,
        BigDecimal caloriesKcal,
        BigDecimal carbohydrateG,
        BigDecimal proteinG,
        BigDecimal fatG,
        BigDecimal sodiumMg,
        String imageUrl,
        List<Step> steps
) {
    public record Step(Integer order, String description, String imageUrl) {
        static Step from(RecipeStep step) {
            return new Step(step.getStepOrder(), step.getDescription(), step.getImageUrl());
        }
    }

    public static RecipeDetailResponse from(Recipe recipe) {
        return new RecipeDetailResponse(
                recipe.getRecipeId(),
                recipe.getName(),
                recipe.getFood() == null ? null : recipe.getFood().getContentId(),
                RecipeDishType.fromLabel(recipe.getDishType()).map(Enum::name).orElse(null),
                RecipeCookingMethod.fromLabel(recipe.getCookingMethod()).map(Enum::name).orElse(null),
                recipe.getIngredients(),
                recipe.getTip(),
                recipe.getHashTag(),
                recipe.getServingSizeG(),
                recipe.getCaloriesKcal(),
                recipe.getCarbohydrateG(),
                recipe.getProteinG(),
                recipe.getFatG(),
                recipe.getSodiumMg(),
                recipe.getImageUrl(),
                recipe.getSteps().stream().map(Step::from).toList());
    }
}
