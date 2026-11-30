package com.init.kwave.trend.dto;

import com.init.kwave.trend.entity.ArticleReview;
import com.init.kwave.trend.entity.TrendBadge;
import com.init.kwave.trend.entity.TrendDescriptionVerdict;
import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemSource;
import com.init.kwave.trend.entity.TrendItemStatus;

import java.time.LocalDateTime;
import java.util.List;

// 관리 페이지의 유행 아이템 (CSV·후보 출신 모두, 숨긴 아이템 포함). 대표 기사 판단 결과를 같이 보여 준다 (#131)
public record TrendItemAdminResponse(
        Integer trendItemId,
        String externalItemId,
        TrendItemSource source,
        String name,
        String description,
        TrendItemStatus status,
        TrendBadge badge,
        String referenceUrl,
        // 관리자가 직접 지정한 링크 (자동 점검이 바꾸거나 내리지 않음)
        boolean referenceManual,
        String articleTitle,
        String articleReason,
        TrendDescriptionVerdict descriptionVerdict,
        List<String> unsupportedClaims,
        LocalDateTime articleCheckedAt
) {
    public static TrendItemAdminResponse from(TrendItem item) {
        ArticleReview r = item.getArticleReview();
        return new TrendItemAdminResponse(item.getTrendItemId(), item.getExternalItemId(), item.getSource(), item.getName(),
                item.getDescription(), item.getStatus(), item.getBadge(), item.getReferenceUrl(), item.isReferenceManual(),
                r == null ? null : r.getArticleTitle(), r == null ? null : r.getArticleReason(),
                r == null ? null : r.getDescriptionVerdict(), r == null ? List.of() : r.claims(),
                r == null ? null : r.getArticleCheckedAt());
    }
}
