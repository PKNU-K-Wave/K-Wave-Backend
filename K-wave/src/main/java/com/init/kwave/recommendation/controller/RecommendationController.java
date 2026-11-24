package com.init.kwave.recommendation.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.recommendation.dto.PersonalRecommendationResponse;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.recommendation.personal.PersonalRecommendationService;
import com.init.kwave.recommendation.personal.RecommendationType;
import com.init.kwave.recommendation.service.RecommendationService;
import com.init.kwave.video.controller.VideoRequestParams;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

    private static final int MAX_PAGE_SIZE = 50;
    private static final String DEFAULT_LANGUAGE = "en";

    private final RecommendationService recommendationService;
    private final PersonalRecommendationService personalRecommendationService;

    @GetMapping("/tags")
    // lang 을 안 보내면 원본 장르 이름 그대로 (프론트에 저장된 취향 태그 호환), 보내면 요청 언어 장르 이름
    public ResponseEntity<ApiResponse<List<String>>> getTags(
            @RequestParam(required = false) List<String> categories,
            @RequestParam(required = false) String lang
    ) {
        String language = lang == null || lang.isBlank() ? null : SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE);
        return ResponseEntity.ok(ApiResponse.ok(recommendationService.availableTags(categories, language)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<RecommendationResponse>>> getRecommendations(
            @RequestParam(required = false) List<String> categories,
            @RequestParam(required = false) List<String> tags,
            @RequestParam(defaultValue = "12") int limit,
            @RequestParam(required = false) Integer contentId,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                recommendationService.recommend(categories, tags, limit, contentId,
                        SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))
        ));
    }

    // 내 찜 기반 개인화 추천. Bearer 토큰 필요, type 별로 취향을 따로 계산한다
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<Page<PersonalRecommendationResponse>>> getMyRecommendations(
            @AuthenticationPrincipal Integer userId,
            @RequestParam String type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String lang
    ) {
        if (page < 0) {
            throw new IllegalArgumentException("page 는 0 이상이어야 합니다");
        }
        if (size < 1) {
            throw new IllegalArgumentException("size 는 1 이상이어야 합니다");
        }
        return ResponseEntity.ok(ApiResponse.ok(personalRecommendationService.recommend(
                userId,
                RecommendationType.from(type),
                page,
                Math.min(size, MAX_PAGE_SIZE),
                VideoRequestParams.language(lang)
        )));
    }
}
