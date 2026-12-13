package com.init.kwave.chat.dto;

import com.fasterxml.jackson.databind.JsonNode;

// AI 엔진이 부른 도구 한 번 (round 는 몇 번째 왕복인지, 1부터). 평가 세트로 도구 선택 정확도를 채점할 때 쓴다
public record ChatToolCall(int round, String name, JsonNode args, boolean error) {
}
