package com.init.kwave.trend.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.trend.dto.TrendItemImportResult;
import com.init.kwave.trend.dto.TrendItemRefreshResult;
import com.init.kwave.trend.dto.TrendRefreshResult;
import com.init.kwave.trend.entity.TrendSource;
import com.init.kwave.trend.service.TrendChartCollector;
import com.init.kwave.trend.service.TrendItemCsvImportService;
import com.init.kwave.trend.service.TrendItemRefresher;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@RestController
@Tag(name = "데이터 적재", description = "트렌드 차트·유행 아이템 적재와 수동 갱신")
@RequestMapping("/api/v1/import/trends")
@RequiredArgsConstructor
public class TrendImportController {

    private final TrendChartCollector collector;
    private final TrendItemCsvImportService itemImportService;
    private final TrendItemRefresher itemRefresher;

    // 유행 아이템 적재 (K-Trend/k_trend_item.csv). 다시 적재하면 CSV 값으로 덮어쓴다
    @PostMapping("/items")
    public ResponseEntity<ApiResponse<TrendItemImportResult>> importItems(@RequestParam String path) {
        return ResponseEntity.ok(ApiResponse.ok(itemImportService.importItems(Path.of(path)), "유행 아이템 CSV 적재 완료"));
    }

    // 유행 아이템 번역 적재 (K-Trend/k_trend_item_translation.csv, en/ja/zh, 아이템 적재 이후에 호출)
    @PostMapping("/items/translations")
    public ResponseEntity<ApiResponse<TrendItemImportResult>> importItemTranslations(@RequestParam String path) {
        return ResponseEntity.ok(ApiResponse.ok(itemImportService.importTranslations(Path.of(path)), "유행 아이템 번역 CSV 적재 완료"));
    }

    // 유행 아이템 검색 추이(네이버 데이터랩)·배지를 스케줄을 기다리지 않고 바로 다시 계산한다
    @PostMapping("/items/refresh")
    public ResponseEntity<ApiResponse<TrendItemRefreshResult>> refreshItems() {
        return ResponseEntity.ok(ApiResponse.ok(itemRefresher.refreshAll()));
    }

    // 스케줄을 기다리지 않고 바로 받는다. source 를 안 주면 둘 다. Netflix 는 이미 받은 주도 다시 받는다
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<List<TrendRefreshResult>>> refresh(@RequestParam(required = false) String source) {
        List<TrendRefreshResult> results = new ArrayList<>();
        TrendSource target = source(source);
        if (target == null || target == TrendSource.APPLE_MUSIC) {
            results.add(collector.collectAppleMusic());
        }
        if (target == null || target == TrendSource.NETFLIX_TV) {
            results.add(collector.collectNetflix(true));
        }
        return ResponseEntity.ok(ApiResponse.ok(results));
    }

    private static TrendSource source(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return TrendSource.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("source 는 APPLE_MUSIC 또는 NETFLIX_TV 여야 합니다: " + value);
        }
    }
}
