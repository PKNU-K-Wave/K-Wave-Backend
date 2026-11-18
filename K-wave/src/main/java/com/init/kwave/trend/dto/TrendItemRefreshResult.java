package com.init.kwave.trend.dto;

import java.time.LocalDate;
import java.util.List;

// 유행 아이템 검색 추이 갱신 결과. enabled=false 면 데이터랩 키가 없어 건너뜀
public record TrendItemRefreshResult(
        boolean enabled,
        LocalDate periodEnd,
        int updated,
        int rising,
        int fading,
        int past,
        List<String> failed
) {
}
