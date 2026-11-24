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
        // 배역 이름 영문 표기 (en·ja·zh 공통, 표기가 없거나 한국어 요청이면 원문)
        String characterName,
        // 원문 배역 이름 (대부분 한국어)
        String originalCharacterName,
        BigDecimal voteAverage,
        Integer voteCount,
        List<String> genres,
        List<String> genreCodes,
        String resolvedLanguage
) {
}
