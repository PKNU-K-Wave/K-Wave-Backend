package com.init.kwave.video.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// 평점 랭킹 전용 응답 (순위·점수 포함)
public record VideoRankResponse(
        int rank,
        Integer contentId,
        String type,
        String title,
        String resolvedLanguage,
        String posterUrl,
        String posterThumbUrl,
        BigDecimal voteAverage,
        Integer voteCount,
        LocalDate releaseDate,
        List<String> genres,
        List<String> genreCodes
) {
}
