package com.init.kwave.trend.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.trend.dto.TrendItemAdminResponse;
import com.init.kwave.trend.dto.TrendItemCheckLogResponse;
import com.init.kwave.trend.dto.TrendItemCheckResult;
import com.init.kwave.trend.dto.TrendItemReferenceRequest;
import com.init.kwave.trend.service.TrendItemArticleChecker;
import com.init.kwave.trend.service.TrendItemArticleWriter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 공개 아이템 대표 기사 관리 (관리 페이지 /admin/trends 가 부른다, #131)
@RestController
@Tag(name = "데이터 적재", description = "유행 아이템 대표 기사 점검·링크 관리")
@RequestMapping("/api/v1/import/trends/items")
@RequiredArgsConstructor
public class TrendItemArticleController {

    private final TrendItemArticleChecker checker;
    private final TrendItemArticleWriter writer;

    // 유행 아이템 전부 (CSV·후보 출신, 숨긴 아이템 포함)와 대표 기사 판단 결과
    @GetMapping
    public ResponseEntity<ApiResponse<List<TrendItemAdminResponse>>> getItems() {
        return ResponseEntity.ok(ApiResponse.ok(writer.items()));
    }

    // 최근 자동 점검 기록 (최대 100건)
    @GetMapping("/checks")
    public ResponseEntity<ApiResponse<List<TrendItemCheckLogResponse>>> getChecks() {
        return ResponseEntity.ok(ApiResponse.ok(writer.recentLogs()));
    }

    // 공개 아이템 전부 대표 기사 다시 점검. force=true 면 최근 점검한 아이템도 다시 본다 (직접 지정 링크는 제외)
    @PostMapping("/reference/refresh")
    public ResponseEntity<ApiResponse<TrendItemCheckResult>> checkAll(@RequestParam(defaultValue = "false") boolean force) {
        return ResponseEntity.ok(ApiResponse.ok(checker.checkAll(force)));
    }

    // 아이템 하나 대표 기사 다시 고르기 (직접 지정한 링크도 다시 고른다)
    @PostMapping("/{trendItemId}/reference/refresh")
    public ResponseEntity<ApiResponse<TrendItemCheckResult.Entry>> checkOne(@PathVariable Integer trendItemId) {
        return ResponseEntity.ok(ApiResponse.ok(checker.checkOne(trendItemId)));
    }

    // 링크 직접 바꾸기 (자동 점검이 바꾸거나 내리지 않게 표시)
    @PutMapping("/{trendItemId}/reference")
    public ResponseEntity<ApiResponse<TrendItemAdminResponse>> changeReference(@PathVariable Integer trendItemId,
                                                                               @RequestBody TrendItemReferenceRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(writer.changeReference(trendItemId, request == null ? null : request.url())));
    }
}
