package com.init.kwave.content.dto;

// 곡·아티스트 인기 지표 CSV 적재 결과 요약 (cleared: CSV 에 없어 인기 지표를 비운 수)
public record PopularityImportResult(
        int totalProcessed,
        int updated,
        int cleared,
        int skippedInvalid,
        int skippedNoTarget
) {
}
