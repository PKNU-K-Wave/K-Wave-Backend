package com.init.kwave.timeline.dto;

// 연도 목록의 한 줄: 그해 곡 수와 영상 수 (다큐 제외)
public record YearCountResponse(int year, long songCount, long videoCount) {
}
