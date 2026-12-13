package com.init.kwave.chat.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import java.util.List;

// toolCalls 는 AI 엔진이 답했을 때만 채운다 (어떤 도구를 어떤 값으로 불렀는지). 규칙 기반 답에서는 응답에 나오지 않는다
public record ChatResponse(String answer, List<RecommendationResponse> suggestions,
                           String responseMode, List<ChatCitation> citations, String conversationToken,
                           @JsonInclude(JsonInclude.Include.NON_NULL) List<ChatToolCall> toolCalls) {
    public ChatResponse(String answer, List<RecommendationResponse> suggestions,
                        String responseMode, List<ChatCitation> citations, String conversationToken) {
        this(answer, suggestions, responseMode, citations, conversationToken, null);
    }
    public ChatResponse(String answer, List<RecommendationResponse> suggestions, String responseMode, List<ChatCitation> citations) {
        this(answer, suggestions, responseMode, citations, null);
    }
    public ChatResponse(String answer, List<RecommendationResponse> suggestions, String responseMode) {
        this(answer, suggestions, responseMode, List.of());
    }
}
