package com.init.kwave.video.dto;

public record ActorResponse(
        Integer actorId,
        // 요청 언어 이름 (번역이 없거나 한국어 요청이면 원문)
        String name,
        // 원문 이름 (대부분 한국어)
        String originalName,
        String profileUrl,
        String profileThumbUrl,
        String characterName
) {
}
