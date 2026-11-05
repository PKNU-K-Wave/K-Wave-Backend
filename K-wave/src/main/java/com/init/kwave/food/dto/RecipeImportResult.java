package com.init.kwave.food.dto;

// 레시피 CSV(k_recipe.csv) 적재 결과 요약. linkedToFood 는 대표 음식에 연결된 레시피 수
public record RecipeImportResult(
        int totalProcessed,
        int inserted,
        int updated,
        int linkedToFood,
        int skipped
) {
}
