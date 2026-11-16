package com.init.kwave.timeline.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.timeline.dto.YearCountResponse;
import com.init.kwave.timeline.dto.YearResponse;
import com.init.kwave.timeline.service.TimelineService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "연도 타임머신", description = "연도별 인기곡 · 화제작 · 데뷔 아티스트")
@RequestMapping("/api/v1/years")
@RequiredArgsConstructor
public class TimelineController {

    private static final int MIN_YEAR = 1900;
    private static final int MAX_YEAR = 2100;
    private static final int MAX_LIMIT = 50;
    // lang 을 안 보내면 곡·영상 API 와 같이 영어로 응답한다
    private static final String DEFAULT_LANGUAGE = "en";

    private final TimelineService timelineService;

    // 곡이나 영상이 있는 연도 목록과 연도별 개수
    @GetMapping
    public ResponseEntity<ApiResponse<List<YearCountResponse>>> getYears() {
        return ResponseEntity.ok(ApiResponse.ok(timelineService.getYears()));
    }

    // 그해 인기곡·화제작·데뷔 아티스트
    @GetMapping("/{year}")
    public ResponseEntity<ApiResponse<YearResponse>> getYear(
            @PathVariable int year,
            @RequestParam(defaultValue = "10") int limit,
            @RequestParam(required = false) String lang
    ) {
        validateYear(year);
        return ResponseEntity.ok(ApiResponse.ok(
                timelineService.getYear(year, clampLimit(limit), SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
    }

    // 1900~2100 밖이면 400
    private static void validateYear(int year) {
        if (year < MIN_YEAR || year > MAX_YEAR) {
            throw new IllegalArgumentException("year 는 " + MIN_YEAR + "~" + MAX_YEAR + " 사이여야 합니다: " + year);
        }
    }

    // limit 가 1 미만이면 400, 50 을 넘으면 50 으로 맞춘다
    private static int clampLimit(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("limit 는 1 이상이어야 합니다");
        }
        return Math.min(limit, MAX_LIMIT);
    }
}
