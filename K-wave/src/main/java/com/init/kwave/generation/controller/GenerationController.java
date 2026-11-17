package com.init.kwave.generation.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.generation.dto.GenerationResponse;
import com.init.kwave.generation.service.GenerationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "K-pop 세대", description = "1~5세대 소개와 대표 아티스트")
@RequestMapping("/api/v1/generations")
@RequiredArgsConstructor
public class GenerationController {

    private static final int MAX_LIMIT = 20;
    // lang 을 안 보내면 아티스트 API 와 같이 영어로 응답한다
    private static final String DEFAULT_LANGUAGE = "en";

    private final GenerationService generationService;

    // 세대 카드 목록. limit 는 세대별 대표 아티스트 수
    @GetMapping
    public ResponseEntity<ApiResponse<List<GenerationResponse>>> getGenerations(
            @RequestParam(defaultValue = "5") int limit,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                generationService.getGenerations(clampLimit(limit), SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
    }

    // limit 가 1 미만이면 400, 20 을 넘으면 20 으로 맞춘다
    private static int clampLimit(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("limit 는 1 이상이어야 합니다");
        }
        return Math.min(limit, MAX_LIMIT);
    }
}
