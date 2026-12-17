package com.init.kwave.song.dto;

import java.util.List;

// 곡 상세의 OST 연결: 이 곡이 나온 작품 + 같은 가수의 다른 OST
public record SongOstConnectionsResponse(
        List<OstVideoResponse> ostOf,
        List<ArtistOstResponse> artistOsts
) {
}
