package com.init.kwave.content.dto;

// 제목·이름 번역(en/zh/ja) CSV 적재 결과 요약 (곡 제목, 아티스트 이름)
public record TitleTranslationImportResult(
        int totalProcessed,
        int inserted,
        int updated,
        int skippedLanguage,
        int skippedEmpty,
        int skippedNoTarget
) {
}
