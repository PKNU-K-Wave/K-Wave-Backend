package com.init.kwave.video.dto;

public record VideoCsvImportResult(
        Integer contentId,
        Long tmdbId,
        String subcategoryCode,
        String title
) {
}
