package com.init.kwave.song.dto;

// 곡 장르·분위기 CSV 적재 결과 요약
public record SongGenreImportResult(
        int totalProcessed,
        int updated,
        int skippedMissingSong
) {
}
