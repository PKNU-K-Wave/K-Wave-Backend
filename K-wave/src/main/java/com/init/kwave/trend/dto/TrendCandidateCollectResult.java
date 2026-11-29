package com.init.kwave.trend.dto;

import java.util.List;

// 후보 수집 결과. enabled=false 면 GEMINI_API_KEY 가 없어 건너뜀
public record TrendCandidateCollectResult(
        boolean enabled,
        // 모은 재료(기사·검색어) 수
        int signals,
        // Gemini 가 유행으로 고른 수
        int drafts,
        int created,
        // 이미 있던 후보라 언급 횟수만 늘린 수
        int updated,
        // 이미 유행 아이템이라 건너뛴 수
        int skippedExisting,
        // 검색 관심도가 기준(50점) 미달이라 저장하지 않은 새 후보 수
        int skippedLowSearch,
        // 자동 승인한 후보 이름 (KWAVE_TREND_AUTO_APPROVE=false 면 비어 있음)
        List<String> autoApproved,
        List<String> errors
) {
}
