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

    public List<String> keywords() {
        return Arrays.stream(searchKeywords.split(KEYWORD_SEPARATOR))
                .map(String::trim)
                .filter(keyword -> !keyword.isEmpty())
                .toList();
    }
}
