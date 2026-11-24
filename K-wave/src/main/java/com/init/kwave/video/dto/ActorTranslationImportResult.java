package com.init.kwave.video.dto;

// 배우 이름 번역(en/zh/ja) CSV 적재 결과 요약. skippedNoActor 는 TMDB 인물 ID 에 해당하는 배우가 DB 에 없는 행
public record ActorTranslationImportResult(
        int totalProcessed,
        int inserted,
        int updated,
        int skippedLanguage,
        int skippedEmpty,
        int skippedNoActor
) {
}
