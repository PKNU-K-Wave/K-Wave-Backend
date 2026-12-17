package com.init.kwave.song.repository;

import java.time.LocalDate;

// 여러 곡의 OST 영상을 한 번에 읽을 때 한 줄: 어느 곡(songContentId)이 어느 영상의 OST 인지 (조회 전용 행)
public record SongOstVideoRow(
        Integer songContentId,
        Integer contentId,
        String type,
        String title,
        LocalDate releaseDate,
        String posterUrl
) {
}
