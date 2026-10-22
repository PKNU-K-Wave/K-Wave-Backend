package com.init.kwave.video.dto;

public record ActorResponse(
        Integer actorId,
        String name,
        String profileUrl,
        String profileThumbUrl,
        String characterName
) {
}
