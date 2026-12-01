package com.init.kwave.trend.service;

import com.init.kwave.trend.entity.TrendAiConfidence;
import com.init.kwave.trend.entity.TrendAiRecommendation;
import com.init.kwave.trend.entity.TrendCandidateStatus;
import com.init.kwave.trend.entity.TrendItemCandidate;

import java.math.BigDecimal;

// 자동 승인 조건 (#104, #131, #133). 넷 다 만족해야 하고, 하나라도 모자라면 대기 목록에 남겨 사람이 본다
public final class TrendAutoApprovePolicy {

    // 검색 관심도 100점 = 기준 검색어와 같은 수준 (저장 기준 50점의 2배)
    static final BigDecimal MIN_SEARCH_SCORE = BigDecimal.valueOf(100);

    private TrendAutoApprovePolicy() {
    }

    public static boolean eligible(TrendItemCandidate c) {
        return c.getStatus() == TrendCandidateStatus.PENDING
                // 1) AI 가 승인 추천, 확신 높음
                && c.getAiRecommendation() == TrendAiRecommendation.APPROVE
                && c.getAiConfidence() == TrendAiConfidence.HIGH
                // 2) 검색 관심도 100점 이상 (점수를 못 구했으면 승인하지 않음)
                && c.getSearchScore() != null && c.getSearchScore().compareTo(MIN_SEARCH_SCORE) >= 0
                // 3) 이틀 이상 언급 (하루 반짝 뉴스 제외)
                && c.getLastSeenOn().isAfter(c.getFirstSeenOn())
                // 4) 대표 기사가 있고 설명의 핵심이 그 기사로 확인됨: SUPPORTED 또는 PARTIAL (#131, #133)
                && c.hasConfirmedArticle();
    }
}
