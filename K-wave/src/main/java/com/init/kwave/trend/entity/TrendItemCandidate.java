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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;

// 자동 수집한 유행 아이템 후보 (승인 전에는 앱에 노출하지 않는다)
@Entity
@Table(name = "trend_item_candidate")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TrendItemCandidate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "trend_item_candidate_id")
    private Integer trendItemCandidateId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "normalized_name", nullable = false, unique = true, length = 100)
    private String normalizedName;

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

    // 근거 기사 JSON 배열
    @Column(name = "evidence", columnDefinition = "TEXT")
    private String evidence;

    // 대표 기사: 유행을 설명하는 기사로 고른 것 (#131). 못 찾았으면 null
    @Column(name = "article_url", length = 500)
    private String articleUrl;

    @Embedded
    private ArticleReview articleReview;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "image_author", length = 255)
    private String imageAuthor;

    @Column(name = "image_license", length = 100)
    private String imageLicense;

    @Column(name = "image_source_url", length = 500)
    private String imageSourceUrl;

    @Column(name = "first_seen_on", nullable = false)
    private LocalDate firstSeenOn;

    @Column(name = "last_seen_on", nullable = false)
    private LocalDate lastSeenOn;

    @Column(name = "mention_count", nullable = false)
    private Integer mentionCount;

    // 검색 관심도: 기준 검색어(떡볶이) 대비 검색량 % (데이터랩으로 못 구하면 null)
    @Column(name = "search_score", precision = 8, scale = 1)
    private BigDecimal searchScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private TrendCandidateStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "reject_reason", length = 20)
    private TrendRejectReason rejectReason;

    // Gemini 가 관리자 판단 기록을 보고 낸 추천 (못 받으면 null)
    @Enumerated(EnumType.STRING)
    @Column(name = "ai_recommendation", length = 10)
    private TrendAiRecommendation aiRecommendation;

    @Enumerated(EnumType.STRING)
    @Column(name = "ai_confidence", length = 10)
    private TrendAiConfidence aiConfidence;

    @Column(name = "ai_reason", length = 500)
    private String aiReason;

    @Column(name = "auto_approved", nullable = false)
    private boolean autoApproved;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "trend_item_id")
    private Integer trendItemId;

    @Builder
    public TrendItemCandidate(String name, String nameRomanized, TrendItemCategory category, String searchKeywords,
                              String description, String example, String exampleRomanized, String evidence,
                              int mentionCount, LocalDate seenOn) {
        this.name = name;
        this.normalizedName = normalize(name);
        this.nameRomanized = nameRomanized;
        this.category = category;
        this.searchKeywords = searchKeywords;
        this.description = description;
        this.example = example;
        this.exampleRomanized = exampleRomanized;
        this.evidence = evidence;
        this.mentionCount = mentionCount;
        this.firstSeenOn = seenOn;
        this.lastSeenOn = seenOn;
        this.status = TrendCandidateStatus.PENDING;
    }

    /** 같은 후보인지 비교하는 기준 이름 (공백 제거, 소문자) **/
    public static String normalize(String name) {
        return name == null ? "" : name.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    // 다시 잡히면 언급 횟수·마지막 발견일·근거만 갱신한다 (초안은 처음 것을 유지)
    public void seenAgain(LocalDate seenOn, int newMentions, String mergedEvidence) {
        this.lastSeenOn = seenOn;
        this.mentionCount += newMentions;
        this.evidence = mergedEvidence;
    }

    // 검색량 점수를 새로 구했을 때만 바꾼다 (못 구했으면 직전 값 유지)
    public void updateSearchScore(Double score) {
        if (score != null) {
            this.searchScore = BigDecimal.valueOf(score).setScale(1, RoundingMode.HALF_UP);
        }
    }

    public void attachImage(String imageUrl, String imageAuthor, String imageLicense, String imageSourceUrl) {
        this.imageUrl = imageUrl;
        this.imageAuthor = imageAuthor;
        this.imageLicense = imageLicense;
        this.imageSourceUrl = imageSourceUrl;
    }

    // 승인 화면에서 고친 값. null 이면 초안을 유지한다
    public void edit(String name, TrendItemCategory category, String nameRomanized, String searchKeywords,
                     String description, String example, String exampleRomanized) {
        if (name != null && !name.isBlank()) {
            this.name = name.trim();
            this.normalizedName = normalize(name);
        }
        if (category != null) this.category = category;
        if (nameRomanized != null) this.nameRomanized = nameRomanized;
        if (searchKeywords != null && !searchKeywords.isBlank()) this.searchKeywords = searchKeywords;
        if (description != null) this.description = description;
        if (example != null) this.example = example;
        if (exampleRomanized != null) this.exampleRomanized = exampleRomanized;
    }

    // 가장 최근 수집 때 받은 AI 추천으로 바꾼다. 추천·확신을 못 받았으면 셋 다 비운다 (예전 판단으로 자동 승인하지 않게)
    public void applyAiReview(TrendAiRecommendation recommendation, TrendAiConfidence confidence, String reason) {
        boolean valid = recommendation != null && confidence != null;
        this.aiRecommendation = valid ? recommendation : null;
        this.aiConfidence = valid ? confidence : null;
        this.aiReason = valid && reason != null ? truncate(reason.trim(), 500) : null;
    }

    public void approve(Integer trendItemId, LocalDateTime reviewedAt, boolean auto) {
        this.status = TrendCandidateStatus.APPROVED;
        this.trendItemId = trendItemId;
        this.reviewedAt = reviewedAt;
        this.autoApproved = auto;
    }

    public void reject(LocalDateTime reviewedAt, TrendRejectReason reason) {
        this.status = TrendCandidateStatus.REJECTED;
        this.reviewedAt = reviewedAt;
        this.rejectReason = reason;
    }

    // 승인했다가 내림: 거절로 바꾸고 이유를 남긴다 (자동 승인 여부·아이템 번호는 기록으로 남긴다)
    public void withdraw(LocalDateTime reviewedAt) {
        reject(reviewedAt, TrendRejectReason.WITHDRAWN);
    }

    // 대표 기사 판단 결과를 저장한다. url 이 null 이면 못 찾은 것
    public void applyArticleReview(String url, ArticleReview review) {
        this.articleUrl = url;
        this.articleReview = review;
    }

    /**
     * 대표 기사가 있고 설명의 핵심(무엇인지·왜 유행인지)이 그 기사로 확인됨 (자동 승인 조건).
     * PARTIAL 은 핵심은 맞고 세부(수치·날짜·재료)만 기사에 없는 경우라 함께 인정한다 (#133). UNSUPPORTED 는 아님
     **/
    public boolean hasConfirmedArticle() {
        if (articleUrl == null || articleReview == null) {
            return false;
        }
        TrendDescriptionVerdict verdict = articleReview.getDescriptionVerdict();
        return verdict == TrendDescriptionVerdict.SUPPORTED || verdict == TrendDescriptionVerdict.PARTIAL;
    }

    /** 자동 거절됐지만 다시 수집될 수 있는 후보인지 (대표 기사 없음·만료) **/
    public boolean reopenable() {
        return status == TrendCandidateStatus.REJECTED && rejectReason != null && rejectReason.reopenable();
    }

    // 자동 거절됐던 후보가 다시 잡히면 대기로 되돌린다. 처음 잡힌 날도 다시 세어 만료·이틀 언급을 새로 판단한다
    public void reopen(LocalDate seenOn) {
        this.status = TrendCandidateStatus.PENDING;
        this.rejectReason = null;
        this.reviewedAt = null;
        this.firstSeenOn = seenOn;
        this.lastSeenOn = seenOn;
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
