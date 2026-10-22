package com.init.kwave.video.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// 배우 필모그래피 항목 (배역명 포함)
public record FilmographyItemResponse(
        Integer contentId,
        String title,
        String posterUrl,
        String posterThumbUrl,
        LocalDate releaseDate,
        String type,
        String characterName,
        BigDecimal voteAverage,
        Integer voteCount,
        List<String> genres,
        List<String> genreCodes,
        String resolvedLanguage
) {
}
