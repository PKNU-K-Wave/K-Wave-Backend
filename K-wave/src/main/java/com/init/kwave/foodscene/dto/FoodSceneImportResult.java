package com.init.kwave.foodscene.dto;

// 작품 속 음식 장면 CSV(k_video_food.csv) 적재 결과 요약.
// skippedNoVideo·skippedNoFood 는 tmdb_id·food_id 에 해당하는 영상·음식이 DB 에 없는 행
public record FoodSceneImportResult(
        int totalProcessed,
        int relationsCreated,
        int scenesInserted,
        int scenesUpdated,
        int skippedNoVideo,
        int skippedNoFood,
        int skippedInvalid
) {
}
