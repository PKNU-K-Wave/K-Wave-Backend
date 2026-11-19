package com.init.kwave.trend.dto;

import java.util.List;

// 기존 대기 후보 정리 결과. enabled=false 면 데이터랩 키가 없어 아무것도 안 함
public record TrendCandidateRescoreResult(
        boolean enabled,
        // 점수가 없던 대기 후보 수
        int checked,
        // 점수를 구해 기준 이상이라 남긴 수
        int kept,
        // 기준 미달이라 거절한 후보 이름
        List<String> rejected,
        // 점수를 못 구해 그대로 둔 후보 이름 (다음 정리 때 다시 시도)
        List<String> failed
) {
}
