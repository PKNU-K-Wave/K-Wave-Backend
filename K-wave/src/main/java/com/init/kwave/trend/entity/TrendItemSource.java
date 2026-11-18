package com.init.kwave.trend.entity;

// 유행 아이템이 어디서 왔는지
public enum TrendItemSource {
    // 팀이 CSV 로 고른 아이템
    CSV,
    // 자동 수집 후보를 관리 페이지에서 승인한 아이템
    CANDIDATE
}
