package com.init.kwave.foodscene.repository;

// 영상 → 음식 연결(FOOD_IN) 하나와 그 장면 설명(한국어 원문)
public record FoodSceneRow(
        Integer relationId,
        Integer videoContentId,
        Integer foodContentId,
        String scene,
        String sourceUrl
) {
}
