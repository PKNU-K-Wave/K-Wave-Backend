package com.init.kwave.trend.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// 차트 섹션 하나. 기간은 Apple 이면 하루(시작=끝), Netflix 면 월~일 한 주. 아직 받은 적 없으면 기간이 null 이고 빈 목록
public record TrendChartSectionResponse(
        LocalDate periodStart,
        LocalDate periodEnd,
        LocalDateTime fetchedAt,
        List<TrendChartItemResponse> entries
) {
    public static TrendChartSectionResponse empty() {
        return new TrendChartSectionResponse(null, null, null, List.of());
    }
}
