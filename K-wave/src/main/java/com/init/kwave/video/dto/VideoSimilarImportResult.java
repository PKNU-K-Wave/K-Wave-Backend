package com.init.kwave.video.dto;

// 비슷한 작품 CSV 적재 결과 — 읽은 줄, 넣은 줄, 적재 전에 지운 줄, 작품이 없어 건너뜀, 형식이 틀려 건너뜀
public record VideoSimilarImportResult(
        int totalProcessed,
        int inserted,
        int deletedBefore,
        int skippedNoVideo,
        int skippedInvalid
) {
}
