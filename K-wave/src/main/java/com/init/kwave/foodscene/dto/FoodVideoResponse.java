package com.init.kwave.foodscene.dto;

// 음식 상세의 "이 음식이 나온 작품" 한 건
public record FoodVideoResponse(
        Integer contentId,
        // MOVIE, DRAMA
        String type,
        // 요청 언어 제목, 번역이 없으면 한국어
        String title,
        Integer year,
        String posterThumbUrl,
        // 요청 언어 장면 설명, 번역이 없으면 한국어 원문
        String scene,
        // scene 의 실제 언어
        String sceneLanguage
) {
}
