package com.init.kwave.filming.dto;

// 작품 상세의 촬영지 한 곳
public record FilmingLocationResponse(
        // 요청 언어 장소 이름, 번역이 없으면 한국어
        String name,
        String nameKo,
        // 요청 언어 시·도, 번역이 없으면 한국어 (서울, 경기 …)
        String region,
        // 요청 언어 장면 설명, 번역이 없으면 한국어 원문. 장면 설명이 없는 곳은 null
        String scene,
        // scene 의 실제 언어
        String sceneLanguage,
        // 관광공사 관광지 사진, 없으면 null
        String imageUrl,
        // 구글맵 링크 (좌표 또는 '장소 이름 + 시·도' 검색)
        String mapUrl
) {
}
