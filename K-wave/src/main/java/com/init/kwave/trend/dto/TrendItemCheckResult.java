package com.init.kwave.trend.dto;

import com.init.kwave.trend.entity.TrendDescriptionVerdict;

import java.util.List;

// 공개 아이템 자동 점검 결과 (#131). 아이템마다 유지·교체·내림, 판단을 못 했거나 건너뛴 것도 같이 보여 준다
public record TrendItemCheckResult(
        int kept,
        int replaced,
        int hiddenNoArticle,
        int hiddenMismatch,
        // 판단을 못 함 (Gemini 키 없음·호출 실패). 아무것도 바꾸지 않음
        int unavailable,
        // 최근 점검했거나 관리자가 직접 지정한 링크라 건너뜀
        int skipped,
        List<Entry> entries
) {
    // outcome: KEPT, REPLACED, HIDDEN_NO_ARTICLE, HIDDEN_MISMATCH, UNAVAILABLE, SKIPPED_RECENT, SKIPPED_MANUAL, SKIPPED_HIDDEN
    public record Entry(Integer trendItemId, String externalItemId, String name, String outcome, String articleUrl,
                        String articleTitle, String reason, TrendDescriptionVerdict descriptionVerdict,
                        List<String> unsupportedClaims) {
    }
}
