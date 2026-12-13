package com.init.kwave.chat.agent;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;

/**
 * AI 엔진이 부를 수 있는 도구 하나. 기존 조회 서비스를 감싸기만 하고 DB 를 고치지 않는다 (읽기 전용).
 * AI 는 이름·설명·받는 값을 읽고 도구를 고르므로 description 문장이 가장 중요하다.
 */
public interface ChatTool {

    /** Gemini 함수 이름 (영문 camelCase) */
    String name();

    /** AI 가 읽는 설명. 짧고 분명하게 — 매 왕복마다 보내는 토큰이다 */
    String description();

    /** 받는 값 (JSON Schema 의 object). 예: {"type":"object","properties":{"name":{"type":"string"}},"required":["name"]} */
    Map<String, Object> parameters();

    /**
     * 실행. 값이 잘못됐으면 IllegalArgumentException 을 던진다 (AI 에게 오류로 돌려준다).
     * 결과는 AI 에게 보낼 짧은 요약과, 화면 카드로 쓸 데이터를 나눠서 돌려준다.
     */
    ToolResult execute(JsonNode args, String language);
}
