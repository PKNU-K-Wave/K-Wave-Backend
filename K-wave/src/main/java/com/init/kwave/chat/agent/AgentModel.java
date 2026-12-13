package com.init.kwave.chat.agent;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/** 도구 호출을 지원하는 언어 모델 한 번 호출 (실제 구현은 Gemini, 테스트는 가짜) */
public interface AgentModel {

    boolean isConfigured();

    /**
     * 대화(contents)와 도구 설명서를 보내고 답을 받는다.
     * contents 는 Gemini 형식 그대로 ({"role":"user","parts":[...]}). 모델 답의 content 는 그대로 다시 넣어야 한다
     * (Gemini 3 계열은 thoughtSignature 를 같이 돌려줘야 함).
     */
    AgentReply generate(String systemInstruction, List<JsonNode> contents,
                        List<Map<String, Object>> declarations, Duration timeout) throws AgentModelException;

    /** allowTools 가 false 면 도구를 더 부르지 못하고 지금까지 결과로 답만 하게 한다 (왕복 한도의 마지막 호출) */
    default AgentReply generate(String systemInstruction, List<JsonNode> contents, List<Map<String, Object>> declarations,
                                Duration timeout, boolean allowTools) throws AgentModelException {
        return generate(systemInstruction, contents, declarations, timeout);
    }
}
