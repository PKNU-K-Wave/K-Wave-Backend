package com.init.kwave.chat.dto;

import com.init.kwave.recommendation.dto.RecommendationResponse;
import java.util.List;

public record ChatResponse(String answer, List<RecommendationResponse> suggestions,
                           String responseMode, List<ChatCitation> citations, String conversationToken) {
    public ChatResponse(String answer, List<RecommendationResponse> suggestions, String responseMode, List<ChatCitation> citations) {
        this(answer, suggestions, responseMode, citations, null);
    }
    public ChatResponse(String answer, List<RecommendationResponse> suggestions, String responseMode) {
        this(answer, suggestions, responseMode, List.of());
    }
}
