package com.init.kwave.trend.client;

// 후보 재료 하나: 어디서(source), 무엇으로(query) 잡힌 기사·검색어 제목과 요약
public record TrendSignal(String source, String query, String title, String summary, String url) {

    public static final String GOOGLE_TRENDS = "GOOGLE_TRENDS";
    public static final String NAVER_NEWS = "NAVER_NEWS";
}
