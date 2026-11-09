package com.init.kwave.food.dto;

import com.init.kwave.food.entity.Recipe;
import com.init.kwave.food.entity.RecipeCookingMethod;
import com.init.kwave.food.entity.RecipeDishType;

import java.math.BigDecimal;

// 레시피 목록 카드 (이름은 한국어). foodId 는 연결된 대표 음식의 content_id, 없으면 null
public record RecipeSummaryResponse(
        Integer recipeId,
        String name,
        Integer foodId,
        String dishType,
        String cookingMethod,
        BigDecimal caloriesKcal,
        String imageUrl
) {
    public static RecipeSummaryResponse from(Recipe recipe) {
        return new RecipeSummaryResponse(
                recipe.getRecipeId(),
                recipe.getName(),
                recipe.getFood() == null ? null : recipe.getFood().getContentId(),
                RecipeDishType.fromLabel(recipe.getDishType()).map(Enum::name).orElse(null),
                RecipeCookingMethod.fromLabel(recipe.getCookingMethod()).map(Enum::name).orElse(null),
                recipe.getCaloriesKcal(),
                recipe.getImageUrl());
    }
}
