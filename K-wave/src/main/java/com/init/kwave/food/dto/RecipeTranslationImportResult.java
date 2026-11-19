package com.init.kwave.food.dto;

// 레시피(또는 조리 단계) 번역 CSV 적재 결과
public record RecipeTranslationImportResult(
        int total,
        int inserted,
        int updated,
        // language 가 en/ja/zh 가 아님
        int skippedLanguage,
        // 번역문이 비어 있음
        int skippedEmpty,
        // recipe_id 에 해당하는 레시피(또는 단계)가 없음 (레시피 CSV 먼저 적재)
        int skippedNoRecipe
) {
}
