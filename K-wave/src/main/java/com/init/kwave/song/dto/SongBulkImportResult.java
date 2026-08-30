package com.init.kwave.song.dto;

// 전체 CSV 적재 결과 요약
public record SongBulkImportResult(
        int totalProcessed,
        int imported,
        int skippedDuplicate,
        int skippedMissingArtist
) {
}
