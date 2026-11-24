package com.init.kwave.video.dto;

// 감독·배역 이름 번역 CSV 적재 결과 요약. skippedInvalid 는 인물 ID 가 숫자가 아니거나 원문이 너무 긴 행
public record NameTranslationImportResult(
        int totalProcessed,
        int inserted,
        int updated,
        int skippedLanguage,
        int skippedEmpty,
        int skippedInvalid
) {
}
