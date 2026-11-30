package com.init.kwave.trend.dto;

// 관리자가 아이템 링크를 직접 바꿀 때 (http/https 주소)
public record TrendItemReferenceRequest(String url) {
}
