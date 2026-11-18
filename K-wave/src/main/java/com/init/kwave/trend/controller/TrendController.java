package com.init.kwave.trend.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.trend.dto.TrendItemDetailResponse;
import com.init.kwave.trend.dto.TrendsResponse;
import com.init.kwave.trend.service.TrendItemService;
import com.init.kwave.trend.service.TrendService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "요즘 한국", description = "지금 한국인이 듣는 노래 · 이번 주 한국 넷플릭스 TV Top 10 · 요즘 유행 아이템")
@RequestMapping("/api/v1/trends")
@RequiredArgsConstructor
public class TrendController {

    // lang 을 안 보내면 다른 조회 API 와 같이 영어로 응답한다
    private static final String DEFAULT_LANGUAGE = "en";

    private final TrendService trendService;
    private final TrendItemService trendItemService;

    @GetMapping
    public ResponseEntity<ApiResponse<TrendsResponse>> getTrends(@RequestParam(required = false) String lang) {
        return ResponseEntity.ok(ApiResponse.ok(trendService.getTrends(SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
    }

    // 유행 아이템 상세 (검색 추이 전체, 근거 기사, 이미지 출처)
    @GetMapping("/items/{trendItemId}")
    public ResponseEntity<ApiResponse<TrendItemDetailResponse>> getItem(
            @PathVariable Integer trendItemId,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                trendItemService.getItem(trendItemId, SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
    }
}
