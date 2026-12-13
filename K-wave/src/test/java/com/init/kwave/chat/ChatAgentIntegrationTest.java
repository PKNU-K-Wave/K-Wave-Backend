package com.init.kwave.chat;

import com.init.kwave.chat.agent.ChatAgent;
import com.init.kwave.chat.client.OpenAiChatClient;
import com.init.kwave.chat.dto.ChatRequest;
import com.init.kwave.chat.dto.ChatResponse;
import com.init.kwave.chat.service.CatalogChatService;
import com.init.kwave.chat.service.ChatService;
import com.init.kwave.chat.service.FoodSceneChatService;
import com.init.kwave.chat.service.GroundedDiscoveryService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// ChatService 가 AI 엔진을 먼저 쓰고, 엔진이 못 답하면 기존 규칙 기반 흐름으로 답하는지
class ChatAgentIntegrationTest {

    final CatalogChatService catalog = mock(CatalogChatService.class);
    final OpenAiChatClient llm = mock(OpenAiChatClient.class);
    final GroundedDiscoveryService discovery = mock(GroundedDiscoveryService.class);
    final FoodSceneChatService foodScenes = mock(FoodSceneChatService.class);
    final ChatAgent agent = mock(ChatAgent.class);
    final ChatService service = new ChatService(catalog, llm, discovery, foodScenes);
    final ChatResponse catalogAnswer = new ChatResponse("A database answer.", List.of(), "catalog");

    ChatAgentIntegrationTest() {
        ReflectionTestUtils.setField(service, "agent", agent);
        when(foodScenes.answer(anyString(), anyString(), any())).thenReturn(Optional.empty());
        when(discovery.answer(anyString(), anyString(), any())).thenReturn(Optional.empty());
        when(catalog.answer(anyString(), anyString(), any(), anyList()))
                .thenReturn(new CatalogChatService.Decision(catalogAnswer, true, Map.of()));
    }

    @Test
    void 엔진이_답하면_그_답을_쓰고_기존_흐름은_타지_않는다() {
        ChatResponse agentAnswer = new ChatResponse("Our Beloved Summer.", List.of(), "agent", List.of(), null, List.of());
        when(agent.answer(eq("Recommend a drama starring Choi Woo-shik"), eq("en"), any(), anyList()))
                .thenReturn(Optional.of(agentAnswer));

        ChatResponse response = service.chat(new ChatRequest("Recommend a drama starring Choi Woo-shik", "en", null, List.of()));

        assertThat(response).isEqualTo(agentAnswer);
        verifyNoInteractions(catalog, discovery, foodScenes, llm);
    }

    @Test
    void 엔진이_못_답하면_기존_규칙_기반_흐름으로_답한다() {
        when(agent.answer(anyString(), anyString(), any(), anyList())).thenReturn(Optional.empty());

        ChatResponse response = service.chat(new ChatRequest("recommend movies", "en", null, List.of()));

        assertThat(response).isEqualTo(catalogAnswer);
        verify(catalog).answer(anyString(), eq("en"), any(), anyList());
    }

    @Test
    void 안전_정책_답은_엔진보다_먼저다() {
        ChatResponse response = service.chat(new ChatRequest("What is an OST?", "en", null, List.of()));

        assertThat(response.answer()).contains("Original Soundtrack");
        verifyNoInteractions(agent);
    }
}
