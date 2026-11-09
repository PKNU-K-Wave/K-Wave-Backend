package com.init.kwave.food.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.food.dto.RecipeDetailResponse;
import com.init.kwave.food.dto.RecipeSummaryResponse;
import com.init.kwave.food.entity.RecipeCookingMethod;
import com.init.kwave.food.entity.RecipeDishType;
import com.init.kwave.food.service.RecipeService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "레시피", description = "식품안전나라 조리식품 레시피 (한국어)")
@RequestMapping("/api/v1/recipes")
@RequiredArgsConstructor
public class RecipeController {

    private static final int MAX_PAGE_SIZE = 50;
    private static final long MAX_OFFSET = 10_000;

    private final RecipeService recipeService;

    // 레시피 목록 (recipeId 순). foodId 는 대표 음식의 content_id
    @GetMapping
    public ResponseEntity<ApiResponse<Page<RecipeSummaryResponse>>> getRecipes(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Integer foodId,
            @RequestParam(required = false) String dishType,
            @RequestParam(required = false) String cookingMethod
    ) {
        int pageSize = clampSize(size);
        validatePage(page, pageSize);
        return ResponseEntity.ok(ApiResponse.ok(recipeService.getRecipes(
                PageRequest.of(page, pageSize, Sort.by("recipeId")),
                foodId,
                dishType == null || dishType.isBlank() ? null : RecipeDishType.fromCode(dishType),
                cookingMethod == null || cookingMethod.isBlank() ? null : RecipeCookingMethod.fromCode(cookingMethod))));
    }

    @GetMapping("/{recipeId}")
    public ResponseEntity<ApiResponse<RecipeDetailResponse>> getRecipe(@PathVariable Integer recipeId) {
        return ResponseEntity.ok(ApiResponse.ok(recipeService.getRecipe(recipeId)));
    }

    // page 가 음수이거나 page × size 가 상한을 넘으면 400 으로 거절한다
    private void validatePage(int page, int pageSize) {
        if (page < 0) {
            throw new IllegalArgumentException("page 는 0 이상이어야 합니다");
        }
        if ((long) page * pageSize > MAX_OFFSET) {
            throw new IllegalArgumentException("page × size 는 " + MAX_OFFSET + " 이하여야 합니다");
        }
    }

    // size 가 1 미만이면 400, 50 을 넘으면 50 으로 맞춘다
    private int clampSize(int size) {
        if (size < 1) {
            throw new IllegalArgumentException("size 는 1 이상이어야 합니다");
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
