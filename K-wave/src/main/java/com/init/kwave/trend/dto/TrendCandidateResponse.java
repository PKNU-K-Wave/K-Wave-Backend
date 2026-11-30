package com.init.kwave.trend.dto;

import com.init.kwave.trend.entity.TrendAiConfidence;
import com.init.kwave.trend.entity.TrendAiRecommendation;
import com.init.kwave.trend.entity.ArticleReview;
import com.init.kwave.trend.entity.TrendCandidateStatus;
import com.init.kwave.trend.entity.TrendDescriptionVerdict;
import com.init.kwave.trend.entity.TrendItemCandidate;
import com.init.kwave.trend.entity.TrendItemCategory;
import com.init.kwave.trend.entity.TrendRejectReason;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

// 관리 페이지의 후보 카드
public record TrendCandidateResponse(
        Integer candidateId,
        String name,
        String nameRomanized,
        TrendItemCategory category,
        List<String> searchKeywords,
        String description,
        String example,
        String exampleRomanized,
        List<TrendCandidateEvidence> evidence,
        String imageUrl,
        String imageAuthor,
        String imageLicense,
        String imageSourceUrl,
        LocalDate firstSeenOn,
        LocalDate lastSeenOn,
        int mentionCount,
        // 검색 관심도: 기준 검색어 대비 검색량 % (못 구했으면 null). 관리 페이지는 "검색 관심도 N점" 으로 보인다
        BigDecimal searchScore,
        TrendCandidateStatus status,
        Integer trendItemId,
        TrendRejectReason rejectReason,
        // Gemini 추천 (못 받았으면 셋 다 null)
        TrendAiRecommendation aiRecommendation,
        TrendAiConfidence aiConfidence,
        String aiReason,
        boolean autoApproved,
        // 대표 기사 (#131): 유행을 설명하는 기사. 못 찾았으면 articleUrl null, articleReason 에 못 찾은 이유
        String articleUrl,
        String articleTitle,
        String articleReason,
        // 설명이 대표 기사로 확인되는지 (SUPPORTED / PARTIAL / UNSUPPORTED, 판단 전이면 null)와 확인 안 되는 문장
        TrendDescriptionVerdict descriptionVerdict,
        List<String> unsupportedClaims,
        LocalDateTime articleCheckedAt
) {
    public static TrendCandidateResponse from(TrendItemCandidate c, List<TrendCandidateEvidence> evidence) {
        return new TrendCandidateResponse(c.getTrendItemCandidateId(), c.getName(), c.getNameRomanized(), c.getCategory(),
                Arrays.stream(c.getSearchKeywords().split("\\|")).map(String::trim).filter(k -> !k.isEmpty()).toList(),
                c.getDescription(), c.getExample(), c.getExampleRomanized(), evidence, c.getImageUrl(), c.getImageAuthor(),
                c.getImageLicense(), c.getImageSourceUrl(), c.getFirstSeenOn(), c.getLastSeenOn(), c.getMentionCount(),
                c.getSearchScore(), c.getStatus(), c.getTrendItemId(), c.getRejectReason(), c.getAiRecommendation(),
                c.getAiConfidence(), c.getAiReason(), c.isAutoApproved(), c.getArticleUrl(),
                review(c, ArticleReview::getArticleTitle), review(c, ArticleReview::getArticleReason),
                review(c, ArticleReview::getDescriptionVerdict),
                c.getArticleReview() == null ? List.of() : c.getArticleReview().claims(),
                review(c, ArticleReview::getArticleCheckedAt));
    }

    private static <T> T review(TrendItemCandidate c, java.util.function.Function<ArticleReview, T> field) {
        return c.getArticleReview() == null ? null : field.apply(c.getArticleReview());
    }
}
