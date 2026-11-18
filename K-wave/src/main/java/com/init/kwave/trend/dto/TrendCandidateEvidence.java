package com.init.kwave.trend.dto;

// 후보의 근거 하나 (뉴스 기사 또는 인기 검색어)
public record TrendCandidateEvidence(String source, String title, String url) {
}
