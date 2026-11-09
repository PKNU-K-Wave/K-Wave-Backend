package com.init.kwave.food.dto;

// 레시피 조리 단계 CSV(k_recipe_step.csv) 적재 결과 요약
public record RecipeStepImportResult(
        int totalProcessed,
        int recipes,
        int steps,
        int skipped
) {
}
