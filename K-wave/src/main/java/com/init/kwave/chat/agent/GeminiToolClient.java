package com.init.kwave.chat.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Gemini function calling 한 번 호출.
 * 키는 챗봇 전용 KWAVE_CHAT_GEMINI_API_KEY 를 먼저 쓰고, 없으면 GEMINI_API_KEY (트렌드 수집과 같은 키)를 쓴다.
 * 키·질문·응답 본문은 로그에 남기지 않는다.
 */
@Component
public class GeminiToolClient implements AgentModel {

    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta/models/";

    private final ObjectMapper mapper;
    private final HttpClient http;
    private final String key;
    private final String model;

    @Autowired
    public GeminiToolClient(ObjectMapper mapper,
                            @Value("${KWAVE_CHAT_GEMINI_API_KEY:${GEMINI_API_KEY:}}") String key,
                            @Value("${KWAVE_CHAT_AGENT_MODEL:gemini-3.1-flash-lite}") String model) {
        this(mapper, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build(), key, model);
    }

    GeminiToolClient(ObjectMapper mapper, HttpClient http, String key, String model) {
        this.mapper = mapper;
        this.http = http;
        this.key = key == null ? "" : key.trim();
        this.model = model == null ? "" : model.trim();
    }

    @Override
    public boolean isConfigured() {
        return !key.isBlank() && model.matches("gemini-[a-zA-Z0-9.-]+");
    }

    public String model() {
        return model;
    }

    @Override
    public AgentReply generate(String systemInstruction, List<JsonNode> contents,
                               List<Map<String, Object>> declarations, Duration timeout) throws AgentModelException {
        return generate(systemInstruction, contents, declarations, timeout, ToolMode.AUTO);
    }

    @Override
    public AgentReply generate(String systemInstruction, List<JsonNode> contents, List<Map<String, Object>> declarations,
                               Duration timeout, ToolMode mode) throws AgentModelException {
        if (!isConfigured()) {
            throw new AgentModelException(AgentModelException.Reason.ERROR, "Gemini 키 또는 모델 없음");
        }
        HttpResponse<String> response;
        try {
            String body = mapper.writeValueAsString(body(mapper, systemInstruction, contents, declarations, mode));
            HttpRequest request = HttpRequest.newBuilder(URI.create(BASE + model + ":generateContent"))
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", key)
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new AgentModelException(AgentModelException.Reason.TIMEOUT, "Gemini 응답 시간 초과", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AgentModelException(AgentModelException.Reason.ERROR, "Gemini 호출 중단", e);
        } catch (IOException e) {
            throw new AgentModelException(AgentModelException.Reason.UNAVAILABLE, "Gemini 연결 실패: " + e.getClass().getSimpleName(), e);
        }
        int status = response.statusCode();
        if (status != 200) {
            throw new AgentModelException(reasonOf(status), "Gemini HTTP " + status);
        }
        try {
            return parse(mapper.readTree(response.body()));
        } catch (IOException e) {
            throw new AgentModelException(AgentModelException.Reason.ERROR, "Gemini 응답 형식 오류", e);
        }
    }

    static AgentModelException.Reason reasonOf(int status) {
        return switch (status) {
            case 402 -> AgentModelException.Reason.NO_CREDIT;
            case 429 -> AgentModelException.Reason.RATE_LIMITED;
            case 500, 502, 503, 504 -> AgentModelException.Reason.UNAVAILABLE;
            default -> AgentModelException.Reason.ERROR;
        };
    }

    /** 요청 본문 (Gemini generateContent) */
    static ObjectNode body(ObjectMapper mapper, String systemInstruction, List<JsonNode> contents,
                           List<Map<String, Object>> declarations) {
        return body(mapper, systemInstruction, contents, declarations, ToolMode.AUTO);
    }

    // 도구 설명서는 대화에 이미 있는 도구 호출 때문에 계속 보내고, mode 로 이번 호출의 도구 사용만 바꾼다
    static ObjectNode body(ObjectMapper mapper, String systemInstruction, List<JsonNode> contents,
                           List<Map<String, Object>> declarations, ToolMode mode) {
        ObjectNode body = mapper.createObjectNode();
        body.putObject("systemInstruction").putArray("parts").addObject().put("text", systemInstruction);
        body.putArray("contents").addAll(contents);
        if (!declarations.isEmpty()) {
            body.putArray("tools").addObject().set("functionDeclarations", mapper.valueToTree(declarations));
            body.putObject("toolConfig").putObject("functionCallingConfig").put("mode", mode.name());
        }
        // 생각 토큰도 출력에 포함되는 모델(3.6 Flash 등)이 잘리지 않게 넉넉히
        body.putObject("generationConfig").put("maxOutputTokens", 2048);
        return body;
    }

    /** 응답에서 모델 content 원본·도구 요청·답 문장·토큰 수를 꺼낸다 */
    static AgentReply parse(JsonNode response) throws AgentModelException {
        JsonNode candidate = response.path("candidates").path(0);
        JsonNode content = candidate.path("content");
        if (candidate.isMissingNode() || !content.isObject()) {
            throw new AgentModelException(AgentModelException.Reason.ERROR, "Gemini 답 없음 (finishReason="
                    + candidate.path("finishReason").asText("") + ", block=" + response.path("promptFeedback").path("blockReason").asText("") + ")");
        }
        List<AgentReply.FunctionCall> calls = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        for (JsonNode part : content.path("parts")) {
            JsonNode call = part.path("functionCall");
            if (call.isObject()) {
                JsonNode args = call.path("args");
                calls.add(new AgentReply.FunctionCall(call.hasNonNull("id") ? call.get("id").asText() : null,
                        call.path("name").asText(), args.isObject() ? args : null));
            } else if (!part.path("thought").asBoolean(false)) {
                text.append(part.path("text").asText(""));
            }
        }
        JsonNode usage = response.path("usageMetadata");
        int output = usage.path("candidatesTokenCount").asInt(0) + usage.path("thoughtsTokenCount").asInt(0);
        return new AgentReply(content, calls, text.toString().strip(), usage.path("promptTokenCount").asInt(0),
                output, candidate.path("finishReason").asText(""));
    }
}
