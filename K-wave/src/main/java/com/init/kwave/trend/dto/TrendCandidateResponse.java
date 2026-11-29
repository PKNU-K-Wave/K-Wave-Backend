package com.init.kwave.trend.dto;

import com.init.kwave.trend.entity.TrendAiConfidence;
import com.init.kwave.trend.entity.TrendAiRecommendation;
import com.init.kwave.trend.entity.TrendCandidateStatus;
import com.init.kwave.trend.entity.TrendItemCandidate;
import com.init.kwave.trend.entity.TrendItemCategory;
import com.init.kwave.trend.entity.TrendRejectReason;

import java.math.BigDecimal;
import java.time.LocalDate;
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
        boolean autoApproved
) {
    public static TrendCandidateResponse from(TrendItemCandidate c, List<TrendCandidateEvidence> evidence) {
        return new TrendCandidateResponse(c.getTrendItemCandidateId(), c.getName(), c.getNameRomanized(), c.getCategory(),
                Arrays.stream(c.getSearchKeywords().split("\\|")).map(String::trim).filter(k -> !k.isEmpty()).toList(),
                c.getDescription(), c.getExample(), c.getExampleRomanized(), evidence, c.getImageUrl(), c.getImageAuthor(),
                c.getImageLicense(), c.getImageSourceUrl(), c.getFirstSeenOn(), c.getLastSeenOn(), c.getMentionCount(),
                c.getSearchScore(), c.getStatus(), c.getTrendItemId(), c.getRejectReason(), c.getAiRecommendation(),
                c.getAiConfidence(), c.getAiReason(), c.isAutoApproved());
    }
}
