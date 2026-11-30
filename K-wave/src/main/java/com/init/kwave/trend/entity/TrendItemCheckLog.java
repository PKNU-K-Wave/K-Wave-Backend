package com.init.kwave.trend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// 공개 아이템 자동 점검 기록 한 건 (#131)
@Entity
@Table(name = "trend_item_check_log")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TrendItemCheckLog {

    public enum Outcome { KEPT, REPLACED, HIDDEN_NO_ARTICLE, HIDDEN_MISMATCH }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "trend_item_check_log_id")
    private Integer trendItemCheckLogId;

    @Column(name = "trend_item_id", nullable = false)
    private Integer trendItemId;

    @Column(name = "checked_at", nullable = false)
    private LocalDateTime checkedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 20)
    private Outcome outcome;

    @Column(name = "article_url", length = 500)
    private String articleUrl;

    @Column(name = "article_title", length = 300)
    private String articleTitle;

    @Column(name = "reason", length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "description_verdict", length = 15)
    private TrendDescriptionVerdict descriptionVerdict;

    public TrendItemCheckLog(Integer trendItemId, LocalDateTime checkedAt, Outcome outcome, String articleUrl,
                             String articleTitle, String reason, TrendDescriptionVerdict descriptionVerdict) {
        this.trendItemId = trendItemId;
        this.checkedAt = checkedAt;
        this.outcome = outcome;
        this.articleUrl = truncate(articleUrl, 500);
        this.articleTitle = truncate(articleTitle, 300);
        this.reason = truncate(reason, 500);
        this.descriptionVerdict = descriptionVerdict;
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
