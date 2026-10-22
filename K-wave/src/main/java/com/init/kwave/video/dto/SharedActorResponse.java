package com.init.kwave.video.dto;

// 연관 작품에 함께 나온 배우 (왜 연결됐는지 보여 주는 근거)
public record SharedActorResponse(
        Integer actorId,
        String name
) {
}
