package com.init.kwave.trend.dto;

// "요즘 한국" 트렌드 페이지: 지금 한국인이 듣는 노래(Apple Music), 이번 주 한국 넷플릭스 TV Top 10
public record TrendsResponse(
        TrendChartSectionResponse songs,
        TrendChartSectionResponse netflix
) {
}
