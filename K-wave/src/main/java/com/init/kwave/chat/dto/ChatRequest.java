package com.init.kwave.chat.dto;

import java.util.List;

public record ChatRequest(
        String message,
        String language,
        ChatContextRequest context,
        List<ChatTurnRequest> history,
        String conversationToken
) {
    public ChatRequest(String message, String language, ChatContextRequest context, List<ChatTurnRequest> history) {
        this(message, language, context, history, null);
    }
}
