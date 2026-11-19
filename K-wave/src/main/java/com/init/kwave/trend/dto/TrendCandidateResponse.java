package com.init.kwave.trend.dto;

import com.init.kwave.trend.entity.TrendCandidateStatus;
import com.init.kwave.trend.entity.TrendItemCandidate;
import com.init.kwave.trend.entity.TrendItemCategory;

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
        // 떡볶이 대비 검색량 % (못 구했으면 null)
        BigDecimal searchScore,
        TrendCandidateStatus status,
        Integer trendItemId
) {
    public static TrendCandidateResponse from(TrendItemCandidate c, List<TrendCandidateEvidence> evidence) {
        return new TrendCandidateResponse(c.getTrendItemCandidateId(), c.getName(), c.getNameRomanized(), c.getCategory(),
                Arrays.stream(c.getSearchKeywords().split("\\|")).map(String::trim).filter(k -> !k.isEmpty()).toList(),
                c.getDescription(), c.getExample(), c.getExampleRomanized(), evidence, c.getImageUrl(), c.getImageAuthor(),
                c.getImageLicense(), c.getImageSourceUrl(), c.getFirstSeenOn(), c.getLastSeenOn(), c.getMentionCount(),
                c.getSearchScore(), c.getStatus(), c.getTrendItemId());
    }
}
