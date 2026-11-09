package com.init.kwave.video.dto;

// 명대사 원문 CSV 적재 결과 요약. skippedInvalidOrder 는 순번이 비었거나 1 이상 정수가 아닌 행
public record FamousLineImportResult(
        int totalProcessed,
        int inserted,
        int updated,
        int skippedEmpty,
        int skippedNoVideo,
        int skippedInvalidOrder
) {
}
