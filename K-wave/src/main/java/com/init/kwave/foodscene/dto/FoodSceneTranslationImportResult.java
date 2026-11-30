package com.init.kwave.foodscene.dto;

// 장면 설명 번역 CSV(k_video_food_translation.csv) 적재 결과 요약.
// skippedNoScene 은 영상·음식이 없거나 장면 CSV 를 아직 적재하지 않아 붙일 장면이 없는 행
public record FoodSceneTranslationImportResult(
        int totalProcessed,
        int inserted,
        int updated,
        int skippedLanguage,
        int skippedEmpty,
        int skippedNoScene
) {
}
