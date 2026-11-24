package com.init.kwave.video.dto;

// 배우 프로필 응답 (출연작 수 포함)
public record ActorProfileResponse(
        Integer actorId,
        // 요청 언어 이름 (번역이 없거나 한국어 요청이면 원문)
        String name,
        // 원문 이름 (대부분 한국어)
        String originalName,
        String profileUrl,
        String profileThumbUrl,
        Long tmdbPersonId,
        long filmographyCount
) {
}
