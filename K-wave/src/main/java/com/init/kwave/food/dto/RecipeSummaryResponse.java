package com.init.kwave.food.dto;

import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.food.entity.Recipe;
import com.init.kwave.food.entity.RecipeCookingMethod;
import com.init.kwave.food.entity.RecipeDishType;
import com.init.kwave.food.entity.RecipeTranslation;

import java.math.BigDecimal;
import java.util.Optional;

// 레시피 목록 카드. 이름은 요청 언어(번역이 없으면 한국어). foodId 는 연결된 대표 음식의 content_id, 없으면 null
public record RecipeSummaryResponse(
        Integer recipeId,
        String name,
        // 이름을 실제로 보여 준 언어. 번역이 없어 한국어로 대신 보여 주면 ko
        String resolvedLanguage,
        Integer foodId,
        // 요리 종류·조리 방법 코드 (필터 값과 같음)
        String dishType,
        String dishTypeName,
        String cookingMethod,
        String cookingMethodName,
        BigDecimal caloriesKcal,
        String imageUrl
) {
    // translation 은 요청 언어 번역 (한국어 요청이거나 번역이 없으면 null)
    public static RecipeSummaryResponse from(Recipe recipe, RecipeTranslation translation, String language) {
        Optional<RecipeDishType> dishType = RecipeDishType.fromLabel(recipe.getDishType());
        Optional<RecipeCookingMethod> cookingMethod = RecipeCookingMethod.fromLabel(recipe.getCookingMethod());
        return new RecipeSummaryResponse(
                recipe.getRecipeId(),
                translation == null ? recipe.getName() : translation.getName(),
                translation == null ? SupportedLanguage.KOREAN : language,
                recipe.getFood() == null ? null : recipe.getFood().getContentId(),
                dishType.map(Enum::name).orElse(null),
                dishType.map(t -> t.nameFor(language)).orElse(recipe.getDishType()),
                cookingMethod.map(Enum::name).orElse(null),
                cookingMethod.map(m -> m.nameFor(language)).orElse(recipe.getCookingMethod()),
                recipe.getCaloriesKcal(),
                recipe.getImageUrl());
    }
}
