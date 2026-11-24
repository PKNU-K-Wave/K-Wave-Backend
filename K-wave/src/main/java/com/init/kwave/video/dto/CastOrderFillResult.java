package com.init.kwave.video.dto;

// 출연 순서 보정 결과 요약
public record CastOrderFillResult(
        int totalRows,
        int filled,
        int unchanged,
        int skippedNoVideo,
        int skippedNoActor,
        // 비어 있던 영상의 감독 TMDB 인물 ID 를 채운 수 (#116)
        int directorsFilled
) {
}
