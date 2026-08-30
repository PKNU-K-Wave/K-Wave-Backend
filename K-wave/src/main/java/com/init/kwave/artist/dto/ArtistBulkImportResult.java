package com.init.kwave.artist.dto;

// 전체 CSV 적재 결과 요약
public record ArtistBulkImportResult(
        int totalProcessed,
        int imported,
        int skipped,
        int membersCreated
) {
}
