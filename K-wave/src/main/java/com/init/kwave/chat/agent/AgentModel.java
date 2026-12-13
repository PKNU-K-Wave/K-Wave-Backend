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

    /** mode 로 이번 호출의 도구 사용을 정한다 (AUTO, 반드시 부르기 ANY, 못 부르기 NONE) */
    default AgentReply generate(String systemInstruction, List<JsonNode> contents, List<Map<String, Object>> declarations,
                                Duration timeout, ToolMode mode) throws AgentModelException {
        return generate(systemInstruction, contents, declarations, timeout);
    }
}
