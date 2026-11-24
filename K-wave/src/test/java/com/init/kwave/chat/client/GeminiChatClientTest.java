package com.init.kwave.chat.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.chat.dto.ChatResponse;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GeminiChatClientTest {
    private final ObjectMapper mapper=new ObjectMapper();
    private final ChatResponse evidence=new ChatResponse("Catalog pick: Parasite",List.of(
            new RecommendationResponse("video-1","movie",1,1,"Parasite","Bong",null,List.of("Drama"),"A family story",1,List.of())),"catalog");

    @Test void disabledMissingKeyAndMissingEvidenceNeverCallProvider() {
        var builder=RestClient.builder().baseUrl("https://generativelanguage.googleapis.com/v1beta");
        var server=MockRestServiceServer.bindTo(builder).build();
        assertThat(new GeminiChatClient(mapper,"key","gemini-2.5-flash-lite",false,builder.build()).answer("en","recommend",evidence)).isEmpty();
        assertThat(new GeminiChatClient(mapper,"","gemini-2.5-flash-lite",true,builder.build()).answer("en","recommend",evidence)).isEmpty();
        assertThat(new GeminiChatClient(mapper,"key","gemini-2.5-flash-lite",true,builder.build()).answer("en","unrelated",new ChatResponse("No evidence",List.of(),"catalog"))).isEmpty();
        server.verify();
    }

    @Test void sendsOnlyRetrievedEvidenceWithoutToolsAndBoundsOutput() {
        var builder=RestClient.builder().baseUrl("https://generativelanguage.googleapis.com/v1beta");
        var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-lite:generateContent"))
                .andExpect(header("x-goog-api-key","key"))
                .andExpect(jsonPath("$.generationConfig.maxOutputTokens").value(500))
                .andExpect(jsonPath("$.tools").doesNotExist())
                .andRespond(withSuccess("{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"text\":\"Try Parasite from the catalog.\"}]}}]}",MediaType.APPLICATION_JSON));
        var client=new GeminiChatClient(mapper,"key","gemini-2.5-flash-lite",true,builder.build());
        assertThat(client.answer("en","What should I watch first?",evidence)).contains("Try Parasite from the catalog.");
        assertThat(client.answer("en","again",evidence)).isEmpty();
        server.verify();
    }

    @Test void quotaFailureBlockedAndTruncatedAnswersFallBack() {
        for(String body:List.of("{}","{\"candidates\":[{\"finishReason\":\"MAX_TOKENS\"}]}","{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"text\":\"https://invented.example\"}]}}]}")) {
            var builder=RestClient.builder().baseUrl("https://generativelanguage.googleapis.com/v1beta");
            var server=MockRestServiceServer.bindTo(builder).build();
            server.expect(anything()).andRespond(withSuccess(body,MediaType.APPLICATION_JSON));
            assertThat(new GeminiChatClient(mapper,"key","gemini-2.5-flash-lite",true,builder.build()).answer("en","recommend",evidence)).isEmpty();
            server.verify();
        }
        var builder=RestClient.builder().baseUrl("https://generativelanguage.googleapis.com/v1beta");
        var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(anything()).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThat(new GeminiChatClient(mapper,"key","gemini-2.5-flash-lite",true,builder.build()).answer("en","recommend",evidence)).isEmpty();
        server.verify();
    }
}

