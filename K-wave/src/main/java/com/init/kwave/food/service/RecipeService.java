package com.init.kwave.food.service;

import com.init.kwave.food.dto.RecipeDetailResponse;
import com.init.kwave.food.dto.RecipeSummaryResponse;
import com.init.kwave.food.entity.Recipe;
import com.init.kwave.food.entity.RecipeCookingMethod;
import com.init.kwave.food.entity.RecipeDishType;
import com.init.kwave.food.repository.RecipeRepository;
import com.init.kwave.food.repository.RecipeSpecifications;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecipeService {

    private final RecipeRepository recipeRepository;

    /** 레시피 목록 (대표 음식·요리 종류·조리 방법 조건, 모두 선택) **/
    public Page<RecipeSummaryResponse> getRecipes(Pageable pageable, Integer foodId,
                                                  RecipeDishType dishType, RecipeCookingMethod cookingMethod) {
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
        return recipeRepository.findAll(spec, pageable).map(RecipeSummaryResponse::from);
    }

    /** 레시피 상세 (재료·조리 단계·영양) **/
    public RecipeDetailResponse getRecipe(Integer recipeId) {
        Recipe recipe = recipeRepository.findById(recipeId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 레시피입니다: " + recipeId));
        return RecipeDetailResponse.from(recipe);
    }
}
