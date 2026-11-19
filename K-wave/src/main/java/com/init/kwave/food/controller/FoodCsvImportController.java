package com.init.kwave.food.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.food.dto.FoodImportResult;
import com.init.kwave.food.dto.FoodTranslationImportResult;
import com.init.kwave.food.dto.RecipeImportResult;
import com.init.kwave.food.dto.RecipeStepImportResult;
import com.init.kwave.food.dto.RecipeTranslationImportResult;
import com.init.kwave.food.service.FoodCsvImportService;
import com.init.kwave.food.service.FoodTranslationCsvImportService;
import com.init.kwave.food.service.RecipeCsvImportService;
import com.init.kwave.food.service.RecipeTranslationCsvImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Path;

@RestController
@RequestMapping("/api/v1/import")
@RequiredArgsConstructor
public class FoodCsvImportController {

    private final FoodCsvImportService foodCsvImportService;
    private final FoodTranslationCsvImportService foodTranslationCsvImportService;
    private final RecipeCsvImportService recipeCsvImportService;
    private final RecipeTranslationCsvImportService recipeTranslationCsvImportService;

    // 대표 음식 적재 (k_food.csv). 다시 적재하면 CSV 값으로 덮어쓴다
    @PostMapping("/foods")
    public ResponseEntity<ApiResponse<FoodImportResult>> importFoods(@RequestParam String path) {
        return ResponseEntity.ok(ApiResponse.ok(foodCsvImportService.importFoodCsv(Path.of(path)), "음식 CSV 적재 완료"));
    }

    // 음식 이름·소개·주재료·맛·먹는 법 적재 (k_food_translation.csv, ko/en/zh/ja, 음식 적재 이후에 호출)
    @PostMapping("/foods/translations")
    public ResponseEntity<ApiResponse<FoodTranslationImportResult>> importFoodTranslations(@RequestParam String path) {
        return ResponseEntity.ok(ApiResponse.ok(
                foodTranslationCsvImportService.importTranslationCsv(Path.of(path)), "음식 소개 글 CSV 적재 완료"));
    }

    // 레시피 적재 (k_recipe.csv, 음식 적재 이후에 호출해야 대표 음식에 연결된다)
    @PostMapping("/recipes")
    public ResponseEntity<ApiResponse<RecipeImportResult>> importRecipes(@RequestParam String path) {
        return ResponseEntity.ok(ApiResponse.ok(recipeCsvImportService.importRecipeCsv(Path.of(path)), "레시피 CSV 적재 완료"));
    }

    // 레시피 조리 단계 적재 (k_recipe_step.csv, 레시피 적재 이후에 호출)
    @PostMapping("/recipes/steps")
    public ResponseEntity<ApiResponse<RecipeStepImportResult>> importRecipeSteps(@RequestParam String path) {
        return ResponseEntity.ok(ApiResponse.ok(
                recipeCsvImportService.importStepCsv(Path.of(path)), "레시피 조리 단계 CSV 적재 완료"));
    }

    // 레시피 이름·재료·팁·해시태그 번역 적재 (k_recipe_translation.csv, en/ja/zh, 레시피 적재 이후에 호출)
    @PostMapping("/recipes/translations")
    public ResponseEntity<ApiResponse<RecipeTranslationImportResult>> importRecipeTranslations(@RequestParam String path) {
        return ResponseEntity.ok(ApiResponse.ok(
                recipeTranslationCsvImportService.importRecipeTranslations(Path.of(path)), "레시피 번역 CSV 적재 완료"));
    }

    // 조리 단계 번역 적재 (k_recipe_step_translation.csv, en/ja/zh, 조리 단계 적재 이후에 호출)
    @PostMapping("/recipes/steps/translations")
    public ResponseEntity<ApiResponse<RecipeTranslationImportResult>> importRecipeStepTranslations(@RequestParam String path) {
        return ResponseEntity.ok(ApiResponse.ok(
                recipeTranslationCsvImportService.importStepTranslations(Path.of(path)), "조리 단계 번역 CSV 적재 완료"));
    }
}
