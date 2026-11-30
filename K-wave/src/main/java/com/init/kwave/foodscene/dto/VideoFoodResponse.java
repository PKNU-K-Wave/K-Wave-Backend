package com.init.kwave.foodscene.dto;

// 영상 상세의 "이 작품에 나온 음식" 한 건. foodId 는 content_id (음식 상세·찜과 같은 ID)
public record VideoFoodResponse(
        Integer foodId,
        Integer contentId,
        // 요청 언어 음식 이름, 번역이 없으면 한국어
        String name,
        String nameKo,
        String imageUrl,
        // 요청 언어 장면 설명, 번역이 없으면 한국어 원문
        String scene,
        // scene 의 실제 언어
        String sceneLanguage
) {
}
