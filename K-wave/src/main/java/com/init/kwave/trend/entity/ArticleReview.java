package com.init.kwave.trend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

// 대표 기사 판단 결과 (#131). 후보와 아이템이 같은 컬럼 이름으로 쓴다 (기사 주소는 각자: 후보 article_url, 아이템 reference_url)
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ArticleReview {

    private static final int MAX_TITLE = 300;
    private static final int MAX_REASON = 500;
    private static final int MAX_CLAIMS = 1000;

    @Column(name = "article_title", length = 300)
    private String articleTitle;

    @Column(name = "article_reason", length = 500)
    private String articleReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "description_verdict", length = 15)
    private TrendDescriptionVerdict descriptionVerdict;

    // 대표 기사로 확인되지 않는 설명 문장 (줄바꿈 구분)
    @Column(name = "unsupported_claims", length = 1000)
    private String unsupportedClaims;

    @Column(name = "article_checked_at")
    private LocalDateTime articleCheckedAt;

    public ArticleReview(String articleTitle, String articleReason, TrendDescriptionVerdict descriptionVerdict,
                         List<String> unsupportedClaims, LocalDateTime articleCheckedAt) {
        this.articleTitle = truncate(articleTitle, MAX_TITLE);
        this.articleReason = truncate(articleReason, MAX_REASON);
        this.descriptionVerdict = descriptionVerdict;
        this.unsupportedClaims = unsupportedClaims == null || unsupportedClaims.isEmpty()
                ? null : truncate(String.join("\n", unsupportedClaims), MAX_CLAIMS);
        this.articleCheckedAt = articleCheckedAt;
    }

    public List<String> claims() {
        return unsupportedClaims == null ? List.of() : List.of(unsupportedClaims.split("\n"));
    }

    private static String truncate(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
