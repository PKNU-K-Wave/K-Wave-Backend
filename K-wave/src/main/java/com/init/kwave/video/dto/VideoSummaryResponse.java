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
        // 요청 언어 감독 이름 (번역이 없거나 한국어 요청이면 원문)
        String director,
        // 원문 감독 이름 (대부분 한국어)
        String originalDirector,
        String posterUrl,
        String posterThumbUrl,
        List<String> genres,
        List<String> genreCodes,
        List<Integer> relatedContentIds,
        int relatedCount,
        int ostCount
) {
}
