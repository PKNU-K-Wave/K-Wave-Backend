package com.init.kwave.video.dto;

// 명대사 번역(en/zh/ja) CSV 적재 결과 요약. skippedNoLine 은 (작품, 순번)에 해당하는 원문 대사가 없는 행
public record FamousLineTranslationImportResult(
        int totalProcessed,
        int inserted,
        int updated,
        int skippedLanguage,
        int skippedEmpty,
        int skippedNoVideo,
        int skippedNoLine
) {
}
