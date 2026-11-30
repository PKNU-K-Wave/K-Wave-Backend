package com.init.kwave.trend.dto;

import com.init.kwave.trend.entity.TrendDescriptionVerdict;
import com.init.kwave.trend.entity.TrendItemCheckLog;

import java.time.LocalDateTime;

// 자동 점검 기록 한 건 (관리 페이지)
public record TrendItemCheckLogResponse(
        LocalDateTime checkedAt,
        Integer trendItemId,
        String name,
        TrendItemCheckLog.Outcome outcome,
        String articleUrl,
        String articleTitle,
        String reason,
        TrendDescriptionVerdict descriptionVerdict
) {
    public static TrendItemCheckLogResponse from(TrendItemCheckLog log, String name) {
        return new TrendItemCheckLogResponse(log.getCheckedAt(), log.getTrendItemId(), name, log.getOutcome(),
                log.getArticleUrl(), log.getArticleTitle(), log.getReason(), log.getDescriptionVerdict());
    }
}
