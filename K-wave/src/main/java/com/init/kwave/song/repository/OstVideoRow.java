package com.init.kwave.song.repository;

import java.time.LocalDate;

// 곡이 OST 로 나온 영상 한 편 (조회 전용 행)
public record OstVideoRow(
        Integer contentId,
        String type,
        String title,
        LocalDate releaseDate,
        String posterUrl
) {
}
