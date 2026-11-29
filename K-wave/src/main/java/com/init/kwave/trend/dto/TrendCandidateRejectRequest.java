package com.init.kwave.trend.dto;

import com.init.kwave.trend.entity.TrendRejectReason;

import java.util.Locale;

// 거절 이유 (선택). NOT_TREND, NOT_KOREAN, AD, DUPLICATE, OTHER 중 하나, 비우면 이유 없음
public record TrendCandidateRejectRequest(String reason) {

    public TrendRejectReason reasonOrNull() {
        if (reason == null || reason.isBlank()) {
            return null;
        }
        try {
            return TrendRejectReason.valueOf(reason.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("reason 은 NOT_TREND, NOT_KOREAN, AD, DUPLICATE, OTHER 중 하나여야 합니다: " + reason);
        }
    }
}
