package com.init.kwave.food.dto;

// 음식 CSV(k_food.csv) 적재 결과 요약
public record FoodImportResult(
        int totalProcessed,
        int inserted,
        int updated,
        int skipped
) {
}
