package com.init.kwave.food.dto;

import java.util.Set;

// 음식 목록 조건. categoryCode 가 null 이면 전체, excluded 는 빼고 싶은 재료 (PORK, BEEF, SEAFOOD)
// minSpice·maxSpice 는 맵기 범위 (null 이면 조건 없음). 범위를 주면 맵기 정보가 없는 음식은 빠진다 (챗봇 매운·안 매운 추천, #166)
public record FoodListFilter(
        String categoryCode,
        boolean vegetarianOnly,
        Set<String> excluded,
        Integer minSpice,
        Integer maxSpice
) {
    // 맵기 조건 없는 목록 (음식 목록 API 등 기존 호출부)
    public FoodListFilter(String categoryCode, boolean vegetarianOnly, Set<String> excluded) {
        this(categoryCode, vegetarianOnly, excluded, null, null);
    }
}
