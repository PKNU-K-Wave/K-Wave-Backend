package com.init.kwave.chat;

import com.init.kwave.chat.client.GeminiChatClient;
import com.init.kwave.chat.client.OpenAiChatClient;
import com.init.kwave.chat.dto.*;
import com.init.kwave.chat.service.*;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;

class ChatGeminiIntegrationTest {
    final CatalogChatService catalog=mock(CatalogChatService.class);
    final OpenAiChatClient openai=mock(OpenAiChatClient.class);
    final GroundedDiscoveryService discovery=mock(GroundedDiscoveryService.class);
    final FoodSceneChatService foodScenes=mock(FoodSceneChatService.class);
    final GeminiChatClient gemini=mock(GeminiChatClient.class);
    final ChatService service=new ChatService(catalog,openai,discovery,foodScenes);
    final ChatResponse retrieved=new ChatResponse("Catalog result",List.of(
            new RecommendationResponse("video-1","movie",1,1,"Parasite","",null,List.of(),"",1,List.of())),"catalog");

    ChatGeminiIntegrationTest(){ReflectionTestUtils.setField(service,"gemini",gemini);}

    @Test void generationRetainsRetrievedCardIdentityAndOrder() {
        when(catalog.answer(anyString(),anyString(),any(),anyList())).thenReturn(new CatalogChatService.Decision(retrieved,true,Map.of()));
        when(gemini.answer("en","What should I watch first?",retrieved)).thenReturn(Optional.of("Try the retrieved film."));
        var result=service.chat(new ChatRequest("What should I watch first?","en",null,List.of()));
        assertThat(result.answer()).isEqualTo("Try the retrieved film.");
        assertThat(result.suggestions()).isEqualTo(retrieved.suggestions());
        assertThat(result.responseMode()).isEqualTo("llm");
        verifyNoInteractions(openai);
    }
    @Test void unavailableGeminiKeepsDatabaseAnswer() {
        when(discovery.answer(anyString(),anyString(),any())).thenReturn(Optional.of(retrieved));
        when(gemini.answer(anyString(),anyString(),any())).thenReturn(Optional.empty());
        assertThat(service.chat(new ChatRequest("recommend food","en",null,List.of()))).isEqualTo(retrieved);
        verifyNoInteractions(catalog,openai);
    }
    @Test void unverifiedCurrentFactsNeverUseGeminiMemory() {
        when(catalog.answer(anyString(),anyString(),any(),anyList())).thenReturn(new CatalogChatService.Decision(retrieved,true,Map.of()));
        assertThat(service.chat(new ChatRequest("where was this filmed?","en",null,List.of()))).isEqualTo(retrieved);
        verifyNoInteractions(gemini,openai);
    }
}

