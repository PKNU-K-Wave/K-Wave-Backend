package com.init.kwave.video.dto;

// 전체 CSV 적재 결과 요약
public record VideoBulkImportResult(
        int totalProcessed,
        int imported,
        int skipped,
        int actorsCreated,
        int videoActorsLinked
) {
}
