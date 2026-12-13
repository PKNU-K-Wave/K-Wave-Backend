package com.init.kwave.video.dto;

// 이름으로 배우를 찾은 결과 한 명 (동명이인 구분·정렬용으로 출연작 수 포함)
public record ActorSearchResponse(
        Integer actorId,
        // 요청 언어 이름 (번역이 없거나 한국어 요청이면 한국어)
        String name,
        String nameKo,
        String profileThumbUrl,
        long filmographyCount
) {
}
