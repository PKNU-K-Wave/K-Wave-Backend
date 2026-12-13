package com.init.kwave.chat.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeminiToolClientTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void 한_답에_온_도구_요청_여러_개와_id_토큰_수를_읽고_생각_문장은_답에서_뺀다() throws Exception {
        JsonNode response = mapper.readTree("""
                {"candidates":[{"finishReason":"STOP","content":{"role":"model","parts":[
                  {"text":"planning...","thought":true},
                  {"functionCall":{"id":"c1","name":"searchVideos","args":{"query":"Parasite"}},"thoughtSignature":"sig"},
                  {"functionCall":{"name":"searchVideos","args":{"query":"Squid Game"}}}]}}],
                 "usageMetadata":{"promptTokenCount":512,"candidatesTokenCount":20,"thoughtsTokenCount":7}}""");

        AgentReply reply = GeminiToolClient.parse(response);

        assertThat(reply.calls()).extracting(AgentReply.FunctionCall::name).containsExactly("searchVideos", "searchVideos");
        assertThat(reply.calls().get(0).id()).isEqualTo("c1");
        assertThat(reply.calls().get(1).id()).isNull();
        assertThat(reply.calls().get(0).args().path("query").asText()).isEqualTo("Parasite");
        assertThat(reply.text()).isEmpty();
        assertThat(reply.promptTokens()).isEqualTo(512);
        assertThat(reply.outputTokens()).isEqualTo(27);
        // 원본 content 를 그대로 돌려줘야 thoughtSignature 가 유지된다
        assertThat(reply.content().toString()).contains("thoughtSignature");
    }

    @Test
    void 답_문장만_있으면_문장을_돌려준다() throws Exception {
        AgentReply reply = GeminiToolClient.parse(mapper.readTree("""
                {"candidates":[{"finishReason":"STOP","content":{"role":"model","parts":[{"text":"Hello "},{"text":"there"}]}}]}"""));

        assertThat(reply.hasCalls()).isFalse();
        assertThat(reply.text()).isEqualTo("Hello there");
    }

    @Test
    void 답이_없으면_예외다() throws Exception {
        assertThatThrownBy(() -> GeminiToolClient.parse(mapper.readTree("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}")))
                .isInstanceOf(AgentModelException.class).hasMessageContaining("SAFETY");
    }

    @Test
    void HTTP_상태로_실패_사유를_나눈다() {
        assertThat(GeminiToolClient.reasonOf(402)).isEqualTo(AgentModelException.Reason.NO_CREDIT);
        assertThat(GeminiToolClient.reasonOf(429)).isEqualTo(AgentModelException.Reason.RATE_LIMITED);
        assertThat(GeminiToolClient.reasonOf(503)).isEqualTo(AgentModelException.Reason.UNAVAILABLE);
        assertThat(GeminiToolClient.reasonOf(400)).isEqualTo(AgentModelException.Reason.ERROR);
    }

    @Test
    void 요청_본문에_지시문_대화_도구_설명서를_담는다() {
        JsonNode body = GeminiToolClient.body(mapper, "be brief",
                List.of(mapper.createObjectNode().put("role", "user")),
                List.of(Map.of("name", "findActor", "description", "d", "parameters", Map.of("type", "object"))));

        assertThat(body.path("systemInstruction").path("parts").path(0).path("text").asText()).isEqualTo("be brief");
        assertThat(body.path("contents")).hasSize(1);
        assertThat(body.path("tools").path(0).path("functionDeclarations").path(0).path("name").asText()).isEqualTo("findActor");
        assertThat(body.path("toolConfig").path("functionCallingConfig").path("mode").asText()).isEqualTo("AUTO");
        JsonNode last = GeminiToolClient.body(mapper, "s", List.of(),
                List.of(Map.of("name", "findActor", "description", "d", "parameters", Map.of("type", "object"))), ToolMode.NONE);
        assertThat(last.path("toolConfig").path("functionCallingConfig").path("mode").asText()).isEqualTo("NONE");
    }

    @Test
    void 키나_모델_이름이_없으면_설정_안_된_것으로_본다() {
        assertThat(new GeminiToolClient(mapper, java.net.http.HttpClient.newHttpClient(), "", "gemini-3.1-flash-lite").isConfigured()).isFalse();
        assertThat(new GeminiToolClient(mapper, java.net.http.HttpClient.newHttpClient(), "k", "bad model").isConfigured()).isFalse();
        assertThat(new GeminiToolClient(mapper, java.net.http.HttpClient.newHttpClient(), "k", "gemini-3.1-flash-lite").isConfigured()).isTrue();
    }
}
