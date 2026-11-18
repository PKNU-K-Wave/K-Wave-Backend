package com.init.kwave.trend.dto;

import java.util.List;

// 유행 아이템(또는 번역) CSV 적재 결과. skipped 는 건너뛴 행과 이유
public record TrendItemImportResult(
        int total,
        int inserted,
        int updated,
        List<String> skipped
) {
}
