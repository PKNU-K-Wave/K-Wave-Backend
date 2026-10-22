package com.init.kwave.video.dto;

// 출연 순서 보정 결과 요약
public record CastOrderFillResult(
        int totalRows,
        int filled,
        int unchanged,
        int skippedNoVideo,
        int skippedNoActor
) {
}
