package com.init.kwave.foodscene.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.foodscene.dto.FoodSceneImportResult;
import com.init.kwave.foodscene.dto.FoodSceneTranslationImportResult;
import com.init.kwave.foodscene.service.FoodSceneCsvImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Path;

@RestController
@RequestMapping("/api/v1/import/relations")
@RequiredArgsConstructor
public class FoodSceneImportController {

    private final FoodSceneCsvImportService foodSceneCsvImportService;

    // 작품 속 음식 장면 적재 (k_video_food.csv). 영상·음식 적재 이후에 호출. 다시 적재하면 장면 설명·출처를 덮어쓴다
    @PostMapping("/food-in")
    public ResponseEntity<ApiResponse<FoodSceneImportResult>> importFoodScenes(@RequestParam String path) {
        return ResponseEntity.ok(ApiResponse.ok(
                foodSceneCsvImportService.importSceneCsv(Path.of(path)), "작품 속 음식 장면 CSV 적재 완료"));
    }

    // 장면 설명 번역 적재 (k_video_food_translation.csv, en/ja/zh, 장면 적재 이후에 호출)
    @PostMapping("/food-in/translations")
    public ResponseEntity<ApiResponse<FoodSceneTranslationImportResult>> importFoodSceneTranslations(@RequestParam String path) {
        return ResponseEntity.ok(ApiResponse.ok(
                foodSceneCsvImportService.importTranslationCsv(Path.of(path)), "작품 속 음식 장면 번역 CSV 적재 완료"));
    }
}
