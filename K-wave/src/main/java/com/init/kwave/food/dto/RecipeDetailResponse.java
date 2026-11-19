package com.init.kwave.food.dto;

import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.food.entity.Recipe;
import com.init.kwave.food.entity.RecipeCookingMethod;
import com.init.kwave.food.entity.RecipeDishType;
import com.init.kwave.food.entity.RecipeStep;
import com.init.kwave.food.entity.RecipeTranslation;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// 레시피 상세 (식품안전나라 조리식품 레시피). 출처 표시: 식품의약품안전처
// 이름·재료·팁·해시태그·단계는 요청 언어 (번역이 없으면 한국어 원문, 번역은 Gemini 기계 번역)
public record RecipeDetailResponse(
        Integer recipeId,
        String name,
        // 이름·재료·팁을 실제로 보여 준 언어. 번역이 없어 한국어로 대신 보여 주면 ko
        String resolvedLanguage,
        Integer foodId,
        String dishType,
        String dishTypeName,
        String cookingMethod,
        String cookingMethodName,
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
    // 단계마다 번역이 없으면 그 단계만 한국어 원문 (resolvedLanguage 로 구분)
    public record Step(Integer order, String description, String resolvedLanguage, String imageUrl) {
        static Step from(RecipeStep step, String translated, String language) {
            return translated == null
                    ? new Step(step.getStepOrder(), step.getDescription(), SupportedLanguage.KOREAN, step.getImageUrl())
                    : new Step(step.getStepOrder(), translated, language, step.getImageUrl());
        }
    }

    // translation 은 요청 언어 레시피 번역, stepTranslations 는 단계 순번 → 번역문 (한국어 요청이면 둘 다 비어 있다)
    public static RecipeDetailResponse from(Recipe recipe, RecipeTranslation translation,
                                            Map<Integer, String> stepTranslations, String language) {
        Optional<RecipeDishType> dishType = RecipeDishType.fromLabel(recipe.getDishType());
        Optional<RecipeCookingMethod> cookingMethod = RecipeCookingMethod.fromLabel(recipe.getCookingMethod());
        boolean translated = translation != null;
        return new RecipeDetailResponse(
                recipe.getRecipeId(),
                translated ? translation.getName() : recipe.getName(),
                translated ? language : SupportedLanguage.KOREAN,
                recipe.getFood() == null ? null : recipe.getFood().getContentId(),
                dishType.map(Enum::name).orElse(null),
                dishType.map(t -> t.nameFor(language)).orElse(recipe.getDishType()),
                cookingMethod.map(Enum::name).orElse(null),
                cookingMethod.map(m -> m.nameFor(language)).orElse(recipe.getCookingMethod()),
                translated ? translation.getIngredients() : recipe.getIngredients(),
                translated ? translation.getTip() : recipe.getTip(),
                translated ? translation.getHashTag() : recipe.getHashTag(),
                recipe.getServingSizeG(),
                recipe.getCaloriesKcal(),
                recipe.getCarbohydrateG(),
                recipe.getProteinG(),
                recipe.getFatG(),
                recipe.getSodiumMg(),
                recipe.getImageUrl(),
                recipe.getSteps().stream()
                        .map(step -> Step.from(step, stepTranslations.get(step.getStepOrder()), language))
                        .toList());
    }
}
