package com.init.kwave.trend.dto;

import com.init.kwave.trend.entity.TrendSource;

import java.time.LocalDate;

// 수집 결과. skipped 는 이미 저장된 기간이라 다시 받지 않은 경우 (Netflix 주간)
public record TrendRefreshResult(
        TrendSource source,
        LocalDate periodDate,
        int saved,
        int linked,
        boolean skipped
) {
}
