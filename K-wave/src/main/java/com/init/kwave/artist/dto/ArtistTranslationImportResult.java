package com.init.kwave.artist.dto;

// 아티스트 소개·팬덤 번역(en/zh/ja) CSV 적재 결과 요약
public record ArtistTranslationImportResult(
        int totalProcessed,
        int inserted,
        int updated,
        int skippedLanguage,
        int skippedEmpty,
        int skippedNoArtist
) {
}
