package com.init.kwave.filming.dto;

// 촬영지 CSV 적재 결과 — 읽은 줄, 추가·수정·삭제, 작품이 없어 건너뜀, 형식이 틀려 건너뜀
public record FilmingLocationImportResult(
        int totalProcessed,
        int inserted,
        int updated,
        int deleted,
        int skippedNoVideo,
        int skippedInvalid
) {
}
