package com.init.kwave.video.dto;

// 연관 작품에 함께 나온 배우 (왜 연결됐는지 보여 주는 근거)
public record SharedActorResponse(
        Integer actorId,
        // 요청 언어 이름 (번역이 없거나 한국어 요청이면 원문)
        String name,
        // 원문 이름 (대부분 한국어)
        String originalName
) {
}
