package com.init.kwave.food.dto;

// 음식 이름·소개 글(ko/en/zh/ja) CSV 적재 결과 요약
public record FoodTranslationImportResult(
        int totalProcessed,
        int inserted,
        int updated,
        int skippedLanguage,
        int skippedEmpty,
        int skippedNoFood
) {
}
