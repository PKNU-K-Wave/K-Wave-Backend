package com.init.kwave.song.repository;

import java.time.LocalDate;

// 같은 가수의 OST 곡과 그 곡이 나온 영상 한 쌍 (조회 전용 행)
public record ArtistOstRow(
        Integer songId,
        Integer songContentId,
        String songTitle,
        String albumImgUrl,
        Integer videoContentId,
        String videoType,
        String videoTitle,
        LocalDate videoReleaseDate,
        String videoPosterUrl
) {
}
