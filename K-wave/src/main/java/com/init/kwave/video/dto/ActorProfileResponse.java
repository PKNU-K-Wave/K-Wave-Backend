package com.init.kwave.video.dto;

// 배우 프로필 응답 (출연작 수 포함)
public record ActorProfileResponse(
        Integer actorId,
        String name,
        String profileUrl,
        String profileThumbUrl,
        Long tmdbPersonId,
        long filmographyCount
) {
}
