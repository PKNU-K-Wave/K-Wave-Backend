package com.init.kwave.food.dto;

// 음식 분류 필터 칩. foodCount 는 그 분류의 음식 수
public record FoodCategoryResponse(
        String code,
        String name,
        long foodCount
) {
}
