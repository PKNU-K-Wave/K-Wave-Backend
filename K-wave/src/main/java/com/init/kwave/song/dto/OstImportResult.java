package com.init.kwave.song.dto;

// OST CSV 적재 결과 요약
public record OstImportResult(
        int totalProcessed,
        int songsCreated,
        int relationsCreated,
        int skippedExisting,
        int skippedNoVideo,
        int skippedNoArtist,
        int skippedInvalid
) {
}
