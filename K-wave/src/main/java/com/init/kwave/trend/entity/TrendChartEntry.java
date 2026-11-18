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
import java.time.LocalDateTime;

// 외부 차트 한 줄 (출처·기간·순위로 하나)
@Entity
@Table(name = "trend_chart_entry")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TrendChartEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "trend_chart_entry_id")
    private Integer trendChartEntryId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private TrendSource source;

    @Column(name = "period_date", nullable = false)
    private LocalDate periodDate;

    @Column(name = "rank_no", nullable = false)
    private Integer rankNo;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "title_en", length = 255)
    private String titleEn;

    @Column(name = "title_ja", length = 255)
    private String titleJa;

    @Column(name = "title_zh", length = 255)
    private String titleZh;

    @Column(name = "subtitle", length = 255)
    private String subtitle;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "external_url", length = 500)
    private String externalUrl;

    @Column(name = "external_id", length = 50)
    private String externalId;

    @Column(name = "weeks_in_top10")
    private Integer weeksInTop10;

    @Column(name = "is_korean")
    private Boolean isKorean;

    @Column(name = "content_id")
    private Integer contentId;

    @Column(name = "song_id")
    private Integer songId;

    @Column(name = "artist_id")
    private Integer artistId;

    @Column(name = "fetched_at", nullable = false)
    private LocalDateTime fetchedAt;

    @Builder
    public TrendChartEntry(TrendSource source, LocalDate periodDate, Integer rankNo, String title,
                           String titleEn, String titleJa, String titleZh, String subtitle,
                           String imageUrl, String externalUrl, String externalId, Integer weeksInTop10,
                           Boolean isKorean, Integer contentId, Integer songId, Integer artistId, LocalDateTime fetchedAt) {
        this.source = source;
        this.periodDate = periodDate;
        this.rankNo = rankNo;
        this.title = title;
        this.titleEn = titleEn;
        this.titleJa = titleJa;
        this.titleZh = titleZh;
        this.subtitle = subtitle;
        this.imageUrl = imageUrl;
        this.externalUrl = externalUrl;
        this.externalId = externalId;
        this.weeksInTop10 = weeksInTop10;
        this.isKorean = isKorean;
        this.contentId = contentId;
        this.songId = songId;
        this.artistId = artistId;
        this.fetchedAt = fetchedAt;
    }

    /** title 의 언어. 한국어 제목을 못 찾아 영어 제목을 그대로 넣은 경우(TMDB 없음) en, 그 외 ko **/
    public String titleLanguage() {
        return titleEn != null && titleEn.equals(title) ? "en" : "ko";
    }

    /** 요청 언어 제목. 번역이 없으면 null (호출하는 쪽이 title 로 대신한다) **/
    public String titleIn(String language) {
        return switch (language) {
            case "en" -> titleEn;
            case "ja" -> titleJa;
            case "zh" -> titleZh;
            default -> null;
        };
    }
}
