package com.init.kwave.video.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record VideoResponse(
        Integer contentId,
        String type,
        String title,
        String description,
        String resolvedLanguage,
        String culturalBackground,
        LocalDate releaseDate,
        BigDecimal voteAverage,
        Integer voteCount,
        String director,
        String posterUrl,
        String posterThumbUrl,
        Integer seasonCount,
        Integer totalEpisodes,
        List<SeasonResponse> seasons,
        List<String> genres,
        List<String> genreCodes,
        List<ActorResponse> actors,
        List<FamousLineResponse> famousLines,
        List<OstResponse> osts,
        long ostCount,
        List<RelatedContentResponse> relatedContents,
        long relatedCount
) {
}
