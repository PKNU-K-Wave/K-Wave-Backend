package com.init.kwave.trend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

// 유행 아이템 하나 (팀이 CSV 로 고른 것). 배지·상태는 검색 추이로 매주 바뀐다
@Entity
@Table(name = "trend_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TrendItem {

    private static final String KEYWORD_SEPARATOR = "\\|";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "trend_item_id")
    private Integer trendItemId;

    @Column(name = "external_item_id", nullable = false, unique = true, length = 20)
    private String externalItemId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 10)
    private TrendItemSource source = TrendItemSource.CSV;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "name_romanized", length = 100)
    private String nameRomanized;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20)
    private TrendItemCategory category;

    @Column(name = "search_keywords", nullable = false, length = 255)
    private String searchKeywords;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "example", length = 500)
    private String example;

    @Column(name = "example_romanized", length = 500)
    private String exampleRomanized;

    @Column(name = "reference_url", length = 500)
    private String referenceUrl;

    // 대표 기사 판단 결과 (#131). 링크는 reference_url
    @Embedded
    private ArticleReview articleReview;

    // 관리자가 직접 지정한 링크면 자동 점검이 바꾸거나 내리지 않는다
    @Column(name = "reference_manual", nullable = false)
    private boolean referenceManual;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "image_author", length = 255)
    private String imageAuthor;

    @Column(name = "image_license", length = 100)
    private String imageLicense;

    @Column(name = "image_source_url", length = 500)
    private String imageSourceUrl;

    @Column(name = "started_on", nullable = false)
    private LocalDate startedOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private TrendItemStatus status = TrendItemStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(name = "badge", length = 10)
    private TrendBadge badge;

    @Column(name = "trend_updated_on")
    private LocalDate trendUpdatedOn;

    @Builder
    public TrendItem(String externalItemId, TrendItemSource source, String name, String nameRomanized, TrendItemCategory category,
                     String searchKeywords, String description, String example, String exampleRomanized,
                     String referenceUrl, String imageUrl, String imageAuthor, String imageLicense,
                     String imageSourceUrl, LocalDate startedOn) {
        this.externalItemId = externalItemId;
        this.source = source == null ? TrendItemSource.CSV : source;
        this.status = TrendItemStatus.ACTIVE;
        update(name, nameRomanized, category, searchKeywords, description, example, exampleRomanized,
                referenceUrl, imageUrl, imageAuthor, imageLicense, imageSourceUrl, startedOn);
    }

    // CSV 를 다시 적재하면 팀이 쓴 값만 바꾼다 (배지·상태는 검색 추이가 정한다)
    public void update(String name, String nameRomanized, TrendItemCategory category, String searchKeywords,
                       String description, String example, String exampleRomanized, String referenceUrl,
                       String imageUrl, String imageAuthor, String imageLicense, String imageSourceUrl,
                       LocalDate startedOn) {
        this.name = name;
        this.nameRomanized = nameRomanized;
        this.category = category;
        this.searchKeywords = searchKeywords;
        this.description = description;
        this.example = example;
        this.exampleRomanized = exampleRomanized;
        this.referenceUrl = referenceUrl;
        this.imageUrl = imageUrl;
        this.imageAuthor = imageAuthor;
        this.imageLicense = imageLicense;
        this.imageSourceUrl = imageSourceUrl;
        this.startedOn = startedOn;
    }

    // 내린 아이템은 검색 추이를 다시 계산해도 숨김을 유지한다
    public void applyTrend(TrendBadge badge, TrendItemStatus status, LocalDate updatedOn) {
        this.badge = badge;
        if (this.status != TrendItemStatus.HIDDEN) {
            this.status = status;
        }
        this.trendUpdatedOn = updatedOn;
    }

    public void hide() {
        this.status = TrendItemStatus.HIDDEN;
    }

    public boolean isHidden() {
        return status == TrendItemStatus.HIDDEN;
    }

    // 자동 점검·다시 고르기 결과. url 이 null 이면 링크는 그대로 두고 판단 결과만 남긴다. 자동 판단이라 직접 지정 표시는 푼다
    public void applyArticleReview(String url, ArticleReview review) {
        if (url != null) {
            this.referenceUrl = url;
        }
        this.articleReview = review;
        this.referenceManual = false;
    }

    // 관리자가 링크를 직접 바꿈. 사람이 고른 링크라 자동 판단 결과는 비우고 자동 점검에서 건드리지 않게 표시한다
    public void changeReferenceUrl(String url) {
        this.referenceUrl = url;
        this.articleReview = null;
        this.referenceManual = true;
    }

    public List<String> keywords() {
        return Arrays.stream(searchKeywords.split(KEYWORD_SEPARATOR))
                .map(String::trim)
                .filter(keyword -> !keyword.isEmpty())
                .toList();
    }
}
