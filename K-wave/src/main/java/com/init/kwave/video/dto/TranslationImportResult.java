package com.init.kwave.video.dto;

// 작품 번역(en/zh/ja) CSV 적재 결과 요약
public record TranslationImportResult(
        int totalProcessed,
        int inserted,
        int updated,
        int skippedLanguage,
        int skippedEmpty,
        int skippedNoVideo
) {
}
