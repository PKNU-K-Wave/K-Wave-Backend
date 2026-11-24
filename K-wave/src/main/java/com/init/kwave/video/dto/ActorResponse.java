package com.init.kwave.video.dto;

public record ActorResponse(
        Integer actorId,
        // 요청 언어 이름 (번역이 없거나 한국어 요청이면 원문)
        String name,
        // 원문 이름 (대부분 한국어)
        String originalName,
        String profileUrl,
        String profileThumbUrl,
        // 배역 이름 영문 표기 (en·ja·zh 공통, 표기가 없거나 한국어 요청이면 원문)
        String characterName,
        // 원문 배역 이름 (대부분 한국어)
        String originalCharacterName
) {
}
