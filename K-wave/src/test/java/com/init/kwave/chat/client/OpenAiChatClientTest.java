package com.init.kwave.chat.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class OpenAiChatClientTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test void parsesOnlySafeCitationAnnotationsAndOffsetsAcrossBlocks() throws Exception {
        var result = mapper.readTree("""
                {"output":[{"type":"message","content":[
                  {"type":"output_text","text":"Hello ","annotations":[]},
                  {"type":"output_text","text":"site", "annotations":[
                    {"type":"url_citation","url":"https://example.org/place","title":"Official place","start_index":0,"end_index":4},
                    {"type":"url_citation","url":"javascript:alert(1)","start_index":0,"end_index":4},
                    {"type":"url_citation","url":"https://example.org/bad","start_index":0,"end_index":99}
                  ]}]}]}
                """);
        var answer = OpenAiChatClient.extract(result);
        assertThat(answer.text()).isEqualTo("Hello site");
        assertThat(answer.citations()).hasSize(1);
        assertThat(answer.citations().get(0).startIndex()).isEqualTo(6);
        assertThat(answer.citations().get(0).endIndex()).isEqualTo(10);
    }

    @Test void generalCultureCanUseLlmWithoutDatabaseResults() {
        var builder = RestClient.builder().baseUrl("https://api.openai.com/v1");
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.openai.com/v1/responses"))
                .andExpect(jsonPath("$.tool_choice").value("auto"))
                .andExpect(jsonPath("$.store").value(false))
                .andRespond(withSuccess("""
                    {"status":"completed","output":[{"content":[{"type":"output_text","text":"Honorifics show respect.","annotations":[]}]}]}
                    """, MediaType.APPLICATION_JSON));
        var client = new OpenAiChatClient(mapper, "test-key", "gpt-5-mini", true, builder.build());
        assertThat(client.answerWithSources("en", Map.of("message", "Why honorifics?"), false)).isPresent();
        server.verify();
    }

    @Test void locationRequiresSearchAndRealCitations() {
        var builder = RestClient.builder().baseUrl("https://api.openai.com/v1");
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.openai.com/v1/responses"))
                .andExpect(jsonPath("$.tools[0].type").value("web_search"))
                .andExpect(jsonPath("$.tool_choice").value("required"))
                .andRespond(withSuccess("""
                    {"status":"completed","output":[{"content":[{"type":"output_text","text":"Unverified place", "annotations":[]}]}]}
                    """, MediaType.APPLICATION_JSON));
        var client = new OpenAiChatClient(mapper, "test-key", "gpt-5-mini", true, builder.build());
        assertThat(client.answerWithSources("en", Map.of(), true)).isEmpty();
        server.verify();
    }

    @Test void searchReturnsCitedAnswer() {
        var builder = RestClient.builder().baseUrl("https://api.openai.com/v1");
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.openai.com/v1/responses"))
                .andRespond(withSuccess("""
                    {"status":"completed","output":[{"content":[{"type":"output_text","text":"A verified place [1]", "annotations":[{"type":"url_citation","url":"https://example.org/place","title":"Official place","start_index":17,"end_index":20}]}]}]}
                    """, MediaType.APPLICATION_JSON));
        var client = new OpenAiChatClient(mapper, "test-key", "gpt-5-mini", true, builder.build());
        assertThat(client.answerWithSources("en", Map.of(), true).orElseThrow().citations()).hasSize(1);
        server.verify();
    }

    @Test void missingKeyDisabledSearchAndProviderFailureDoNotFabricateAnswers() {
        var client = new OpenAiChatClient(mapper, "", "gpt-5-mini", true, RestClient.create());
        assertThat(client.answerWithSources("en", Map.of(), false)).isEmpty();
        assertThat(new OpenAiChatClient(mapper, "test", "gpt-5-mini", false, RestClient.create()).answerWithSources("en", Map.of(), true)).isEmpty();
        var builder = RestClient.builder().baseUrl("https://api.openai.com/v1");
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.openai.com/v1/responses")).andRespond(withServerError());
        assertThat(new OpenAiChatClient(mapper, "test", "gpt-5-mini", true, builder.build()).answerWithSources("en", Map.of(), true)).isEmpty();
        server.verify();
    }
}
