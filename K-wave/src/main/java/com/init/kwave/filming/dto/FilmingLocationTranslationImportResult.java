package com.init.kwave.filming.dto;

// 촬영지 번역 CSV 적재 결과 요약.
// skippedNoPlace 는 작품이 없거나 촬영지 CSV 를 아직 적재하지 않아 붙일 촬영지가 없는 행
public record FilmingLocationTranslationImportResult(
        int totalProcessed,
        int inserted,
        int updated,
        int skippedLanguage,
        int skippedEmpty,
        int skippedNoPlace
) {
}
