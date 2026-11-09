package com.init.kwave.food.dto;

import java.util.Set;

// 음식 목록 조건. categoryCode 가 null 이면 전체, excluded 는 빼고 싶은 재료 (PORK, BEEF, SEAFOOD)
public record FoodListFilter(
        String categoryCode,
        boolean vegetarianOnly,
        Set<String> excluded
) {
}
