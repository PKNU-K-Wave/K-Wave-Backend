package com.init.kwave.video.dto;

// 문화 배경 CSV 적재 결과 요약
public record BackgroundImportResult(
        int totalProcessed,
        int imported,
        int skippedEmpty,
        int skippedNoVideo,
        int skippedExisting
) {
}
