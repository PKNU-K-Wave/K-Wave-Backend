package com.init.kwave.trend.dto;

import com.init.kwave.trend.entity.TrendBadge;
import com.init.kwave.trend.entity.TrendItemStatus;
import com.init.kwave.trend.entity.TrendRejectReason;

import java.util.List;

// 승인 결과. 번역·검색 추이는 실패해도 아이템은 등록된다 (번역은 비고, 추이는 다음 정기 갱신 때 계산).
// 대표 기사를 못 찾아 승인 대신 거절했으면 trendItemId 가 null 이고 rejectReason 이 NO_ARTICLE (#131)
public record TrendCandidateApproveResult(
        Integer candidateId,
        Integer trendItemId,
        String externalItemId,
        List<String> translatedLanguages,
        TrendBadge badge,
        TrendItemStatus status,
        List<String> warnings,
        TrendRejectReason rejectReason
) {
    public static TrendCandidateApproveResult rejected(Integer candidateId, TrendRejectReason reason, String message) {
        return new TrendCandidateApproveResult(candidateId, null, null, List.of(), null, null, List.of(message), reason);
    }
}
