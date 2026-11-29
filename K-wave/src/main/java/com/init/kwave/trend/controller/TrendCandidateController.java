package com.init.kwave.trend.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.trend.dto.TrendCandidateApproveRequest;
import com.init.kwave.trend.dto.TrendCandidateApproveResult;
import com.init.kwave.trend.dto.TrendCandidateCollectResult;
import com.init.kwave.trend.dto.TrendCandidateRejectRequest;
import com.init.kwave.trend.dto.TrendCandidateRescoreResult;
import com.init.kwave.trend.dto.TrendCandidateResponse;
import com.init.kwave.trend.entity.TrendCandidateStatus;
import com.init.kwave.trend.service.TrendCandidateApprover;
import com.init.kwave.trend.service.TrendCandidateCollector;
import com.init.kwave.trend.service.TrendCandidateRescorer;
import com.init.kwave.trend.service.TrendCandidateService;
import com.init.kwave.trend.service.TrendItemExportService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

// 유행 아이템 후보 관리 (관리 페이지 /admin/trends 가 부른다). 인증 없음: 주소를 공개하지 않는 것으로 관리
@RestController
@Tag(name = "데이터 적재", description = "유행 아이템 후보 검토·승인과 아이템 내보내기")
@RequestMapping("/api/v1/import/trends")
@RequiredArgsConstructor
public class TrendCandidateController {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final TrendCandidateService candidateService;
    private final TrendCandidateApprover approver;
    private final TrendCandidateCollector collector;
    private final TrendItemExportService exportService;
    private final TrendCandidateRescorer rescorer;

    // 후보 목록 (기본 대기 중). 언급 많은 것, 최근에 잡힌 것부터
    @GetMapping("/candidates")
    public ResponseEntity<ApiResponse<List<TrendCandidateResponse>>> getCandidates(
            @RequestParam(defaultValue = "PENDING") String status) {
        return ResponseEntity.ok(ApiResponse.ok(candidateService.getCandidates(status(status))));
    }

    // 스케줄(매일 08:00)을 기다리지 않고 바로 후보를 모은다
    @PostMapping("/candidates/collect")
    public ResponseEntity<ApiResponse<TrendCandidateCollectResult>> collect() {
        return ResponseEntity.ok(ApiResponse.ok(collector.collect()));
    }

    // 승인: 아이템 등록 → 자동 번역 → 검색 추이·배지. 본문을 비우면 초안 그대로, withImage=false 면 이미지 없이
    @PostMapping("/candidates/{candidateId}/approve")
    public ResponseEntity<ApiResponse<TrendCandidateApproveResult>> approve(
            @PathVariable Integer candidateId,
            @RequestBody(required = false) TrendCandidateApproveRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(approver.approve(candidateId, request)));
    }

    // 검색량 기준이 생기기 전에 쌓인 대기 후보 정리: 점수 없는 후보에 점수를 매기고 검색 관심도 50점 미만은 거절
    @PostMapping("/candidates/rescore")
    public ResponseEntity<ApiResponse<TrendCandidateRescoreResult>> rescore() {
        return ResponseEntity.ok(ApiResponse.ok(rescorer.rescorePending()));
    }

    // 거절: 같은 이름은 다시 대기 목록에 올리지 않는다. 본문 reason(NOT_TREND, NOT_KOREAN, AD, DUPLICATE, OTHER)은 선택
    @PostMapping("/candidates/{candidateId}/reject")
    public ResponseEntity<ApiResponse<TrendCandidateResponse>> reject(
            @PathVariable Integer candidateId,
            @RequestBody(required = false) TrendCandidateRejectRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(candidateService.reject(candidateId,
                request == null ? null : request.reasonOrNull())));
    }

    // 내리기: 승인한 후보의 아이템을 공개 화면에서 빼고 후보는 거절(WITHDRAWN)로 남긴다 (다음 AI 판단의 예시)
    @PostMapping("/candidates/{candidateId}/withdraw")
    public ResponseEntity<ApiResponse<TrendCandidateResponse>> withdraw(@PathVariable Integer candidateId) {
        return ResponseEntity.ok(ApiResponse.ok(candidateService.withdraw(candidateId)));
    }

    // DB 의 아이템을 k_trend_item.csv 형식으로 내려받는다 (데이터 저장소 백업)
    @GetMapping("/items/export/items.csv")
    public ResponseEntity<String> exportItems() {
        return csv("k_trend_item.csv", exportService.itemsCsv());
    }

    // DB 의 번역을 k_trend_item_translation.csv 형식으로 (machine_translated 열 포함)
    @GetMapping("/items/export/translations.csv")
    public ResponseEntity<String> exportTranslations() {
        return csv("k_trend_item_translation.csv", exportService.translationsCsv());
    }

    private static ResponseEntity<String> csv(String fileName, String body) {
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(body);
    }

    private static TrendCandidateStatus status(String value) {
        try {
            return TrendCandidateStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("status 는 PENDING, APPROVED, REJECTED 중 하나여야 합니다: " + value);
        }
    }
}
