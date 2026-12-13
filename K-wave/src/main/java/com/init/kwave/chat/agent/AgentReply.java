package com.init.kwave.chat.agent;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

/**
 * 모델 답 한 번.
 * content 는 대화에 그대로 다시 넣을 원본, calls 는 도구 요청 (한 번에 여러 개 올 수 있음), text 는 도구 요청이 없을 때의 답 문장.
 */
public record AgentReply(JsonNode content, List<FunctionCall> calls, String text,
                         int promptTokens, int outputTokens, String finishReason) {

    public AgentReply {
        calls = calls == null ? List.of() : List.copyOf(calls);
        text = text == null ? "" : text;
    }

    public boolean hasCalls() {
        return !calls.isEmpty();
    }

    /** id 는 Gemini 가 붙여 주면 결과에 그대로 돌려준다 (동시 요청 짝 맞추기), 없으면 null */
    public record FunctionCall(String id, String name, JsonNode args) {
    }
}
