package com.init.kwave.recommendation.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.recommendation.service.RecommendationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "추천", description = "카테고리·태그·작품 기반 추천")
@RequestMapping("/api/v1/recommendations")
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationService recommendationService;

    @GetMapping("/tags")
    public ResponseEntity<ApiResponse<List<String>>> getTags(@RequestParam(required = false) List<String> categories) {
        return ResponseEntity.ok(ApiResponse.ok(recommendationService.availableTags(categories)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<RecommendationResponse>>> getRecommendations(
            @RequestParam(required = false) List<String> categories,
            @RequestParam(required = false) List<String> tags,
            @RequestParam(defaultValue = "12") int limit,
            @RequestParam(required = false) Integer contentId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                recommendationService.recommend(categories, tags, limit, contentId)
        ));
    }
}
