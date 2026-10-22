package com.init.kwave.video.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record VideoSummaryResponse(
        Integer contentId,
        String type,
        String title,
        String description,
        String summary,
        String resolvedLanguage,
        LocalDate releaseDate,
        BigDecimal voteAverage,
        Integer voteCount,
        String director,
        String posterUrl,
        String posterThumbUrl,
        List<String> genres,
        List<String> genreCodes,
        List<Integer> relatedContentIds,
        int relatedCount,
        int ostCount
) {
}
