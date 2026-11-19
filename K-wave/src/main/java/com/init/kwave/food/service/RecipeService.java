package com.init.kwave.food.service;

import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.food.dto.RecipeDetailResponse;
import com.init.kwave.food.dto.RecipeSummaryResponse;
import com.init.kwave.food.entity.Recipe;
import com.init.kwave.food.entity.RecipeCookingMethod;
import com.init.kwave.food.entity.RecipeDishType;
import com.init.kwave.food.entity.RecipeStepTranslation;
import com.init.kwave.food.entity.RecipeTranslation;
import com.init.kwave.food.repository.RecipeRepository;
import com.init.kwave.food.repository.RecipeSpecifications;
import com.init.kwave.food.repository.RecipeStepTranslationRepository;
import com.init.kwave.food.repository.RecipeTranslationRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecipeService {

    private final RecipeRepository recipeRepository;
    private final RecipeTranslationRepository translationRepository;
    private final RecipeStepTranslationRepository stepTranslationRepository;

    /** 레시피 목록 (대표 음식·요리 종류·조리 방법 조건, 모두 선택). 이름은 요청 언어 **/
    public Page<RecipeSummaryResponse> getRecipes(Pageable pageable, Integer foodId,
                                                  RecipeDishType dishType, RecipeCookingMethod cookingMethod,
                                                  String language) {
        Specification<Recipe> spec = RecipeSpecifications.all();
        if (foodId != null) {
            spec = spec.and(RecipeSpecifications.ofFood(foodId));
        }
        if (dishType != null) {
            spec = spec.and(RecipeSpecifications.dishType(dishType.label()));
        }
        if (cookingMethod != null) {
            spec = spec.and(RecipeSpecifications.cookingMethod(cookingMethod.label()));
        }
        Page<Recipe> recipes = recipeRepository.findAll(spec, pageable);
        Map<Integer, RecipeTranslation> translations =
                translations(recipes.getContent().stream().map(Recipe::getRecipeId).toList(), language);
        return recipes.map(recipe -> RecipeSummaryResponse.from(recipe, translations.get(recipe.getRecipeId()), language));
    }

    /** 대표 음식에 연결된 레시피 카드 (음식 상세 안의 레시피 목록) **/
    public List<RecipeSummaryResponse> getRecipesOfFood(Integer foodId, String language) {
        List<Recipe> recipes = recipeRepository.findByFood_ContentIdOrderByRecipeIdAsc(foodId);
        Map<Integer, RecipeTranslation> translations =
                translations(recipes.stream().map(Recipe::getRecipeId).toList(), language);
        return recipes.stream()
                .map(recipe -> RecipeSummaryResponse.from(recipe, translations.get(recipe.getRecipeId()), language))
                .toList();
    }

    /** 레시피 상세 한국어 원문. 챗봇(GroundedDiscoveryService)이 "원문은 한국어" 안내와 함께 쓴다 **/
    public RecipeDetailResponse getRecipe(Integer recipeId) {
        return getRecipe(recipeId, SupportedLanguage.KOREAN);
    }

    /** 레시피 상세 (재료·조리 단계·영양). 글은 요청 언어 **/
    public RecipeDetailResponse getRecipe(Integer recipeId, String language) {
        Recipe recipe = recipeRepository.findById(recipeId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 레시피입니다: " + recipeId));
        if (SupportedLanguage.KOREAN.equals(language)) {
            return RecipeDetailResponse.from(recipe, null, Map.of(), language);
        }
        RecipeTranslation translation = translationRepository.findByRecipeIdAndLanguage(recipeId, language).orElse(null);
        Map<Integer, String> steps = stepTranslationRepository.findByRecipeIdAndLanguage(recipeId, language).stream()
                .collect(Collectors.toMap(RecipeStepTranslation::getStepOrder, RecipeStepTranslation::getDescription));
        return RecipeDetailResponse.from(recipe, translation, steps, language);
    }

    // 요청 언어 번역을 recipe_id 별로 모은다. 한국어 요청이면 원문을 쓰므로 비어 있다
    private Map<Integer, RecipeTranslation> translations(Collection<Integer> recipeIds, String language) {
        if (recipeIds.isEmpty() || SupportedLanguage.KOREAN.equals(language)) {
            return Map.of();
        }
        return translationRepository.findByRecipeIdInAndLanguage(recipeIds, language).stream()
                .collect(Collectors.toMap(RecipeTranslation::getRecipeId, Function.identity()));
    }
}
