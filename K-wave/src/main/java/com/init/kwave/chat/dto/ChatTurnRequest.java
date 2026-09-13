package com.init.kwave.chat.dto;

public record ChatTurnRequest(
        String role,
        String content
) {
}
