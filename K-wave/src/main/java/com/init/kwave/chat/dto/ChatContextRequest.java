package com.init.kwave.chat.dto;

public record ChatContextRequest(
        String contentType,
        Integer domainId,
        Integer contentId,
        String title
) {
}
