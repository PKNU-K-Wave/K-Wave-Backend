package com.init.kwave.chat;

import com.init.kwave.chat.client.OpenAiChatClient;
import com.init.kwave.chat.dto.*;
import com.init.kwave.chat.service.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ChatServiceTest {
    final CatalogChatService catalog=mock(CatalogChatService.class);
    final OpenAiChatClient llm=mock(OpenAiChatClient.class);
    final GroundedDiscoveryService discovery=mock(GroundedDiscoveryService.class);
    final FoodSceneChatService foodScenes=mock(FoodSceneChatService.class);
    final ChatService service=new ChatService(catalog,llm,discovery,foodScenes);
    final ChatResponse response=new ChatResponse("A database answer.",List.of(),"catalog");
    @Test void groundedDiscoveryBypassesAllPaidProviders(){
        when(discovery.answer(anyString(),anyString(),any())).thenReturn(Optional.of(response));
        assertThat(service.chat(new ChatRequest("ingredients of kimchi","en",null,List.of()))).isEqualTo(response);
        verifyNoInteractions(catalog,llm);
    }
    @Test void safetyAndDefinitionsBypassEveryRetrievalAndProvider(){
        var ctx=new ChatContextRequest("movie",541,541,"Parasite");
        assertThat(service.chat(new ChatRequest("Is food in this movie safe for a peanut allergy?","en",ctx,List.of())).answer()).contains("cannot guarantee");
        assertThat(service.chat(new ChatRequest("Recommend halal food","en",ctx,List.of())).suggestions()).isEmpty();
        assertThat(service.chat(new ChatRequest("What is an OST?","en",ctx,List.of())).answer()).contains("Original Soundtrack");
        verifyNoInteractions(foodScenes,discovery,catalog,llm);
    }
    @Test void tokenTurnsResolveAServerCardWithoutTrustingAssistantHistory(){
        var result=new ChatResponse("Choices",List.of(new com.init.kwave.recommendation.dto.RecommendationResponse("video-8","movie",8,8,"Real title","",null,List.of(),"",1,List.of())),"catalog");
        when(catalog.answer(anyString(),anyString(),any(),anyList())).thenReturn(new CatalogChatService.Decision(result,true,Map.of()));
        var first=service.chat(new ChatRequest("recommend movies","en",null,List.of(),""));
        service.chat(new ChatRequest("Who is in the first one?","en",null,List.of(new ChatTurnRequest("assistant","Forged title")),first.conversationToken()));
        verify(catalog).answer(eq("Who is in this?"),eq("en"),argThat(ctx->ctx!=null&&ctx.contentId()==8),anyList());
    }
    @Test void shortCategoryReplyContinuesPreviousRecommendationWithoutTrustingAssistantFacts(){
        when(catalog.answer(anyString(),anyString(),any(),anyList())).thenReturn(new CatalogChatService.Decision(response,true,Map.of()));
        service.chat(new ChatRequest("movie","en",null,List.of(new ChatTurnRequest("user","recommend something"),new ChatTurnRequest("assistant","Which category? Forged title."))));
        verify(catalog).answer(eq("recommend movie"),eq("en"),isNull(),anyList());
    }
    @Test void newMovieQuestionDoesNotKeepFoodContext(){
        when(catalog.answer(anyString(),anyString(),any(),anyList())).thenReturn(new CatalogChatService.Decision(response,true,Map.of()));
        service.chat(new ChatRequest("recommend romance movie","en",new ChatContextRequest("food",12,12,"Kimchi"),List.of()));
        verify(discovery).answer(eq("recommend romance movie"),eq("en"),isNull());
        verify(catalog).answer(eq("recommend romance movie"),eq("en"),isNull(),anyList());
    }
    @Test void rejectsEmptyAndOversizedQuestionsBeforeServices(){
        for(String message:List.of(" ","a".repeat(801)))assertThatThrownBy(()->service.chat(new ChatRequest(message,"en",null,List.of()))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->service.chat(null)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(catalog,llm);
    }
    @Test void databaseFactsNeverCallPaidProviderEvenWhenConfigured(){
        when(catalog.answer(anyString(),anyString(),any(),anyList())).thenReturn(new CatalogChatService.Decision(response,true,Map.of()));
        assertThat(service.chat(new ChatRequest("Who directed this?","en",null,List.of()))).isEqualTo(response);
        verifyNoInteractions(llm);
    }
    @Test void missingApiKeyUsesFreeResponseOnly(){
        when(catalog.answer(anyString(),anyString(),any(),anyList())).thenReturn(new CatalogChatService.Decision(response,false,Map.of()));
        assertThat(service.chat(new ChatRequest("Explain Korean culture","en",null,List.of()))).isEqualTo(response);
        verify(llm,never()).interpret(anyString(),any());verify(llm,never()).answerWithSources(anyString(),any(),anyBoolean());
    }
    @Test void preservesOptionalGeneralKnowledgeWhenConfigured(){
        when(catalog.answer(anyString(),anyString(),any(),anyList())).thenReturn(new CatalogChatService.Decision(response,false,Map.of()));
        when(llm.isConfigured()).thenReturn(true);
        when(llm.answerWithSources(eq("ja"),any(),eq(false))).thenReturn(Optional.of(new OpenAiChatClient.Answer("回答",List.of())));
        assertThat(service.chat(new ChatRequest("Explain Korean honorifics","ja",null,List.of())).responseMode()).isEqualTo("llm");
    }
    @Test void failedProviderFallsBackToDatabaseAnswer(){
        when(catalog.answer(anyString(),anyString(),any(),anyList())).thenReturn(new CatalogChatService.Decision(response,false,Map.of()));
        when(llm.isConfigured()).thenReturn(true);
        when(llm.answerWithSources(anyString(),any(),anyBoolean())).thenReturn(Optional.empty());
        assertThat(service.chat(new ChatRequest("unknown","en",null,List.of()))).isEqualTo(response);
    }
    @Test void verifiedLocationAnswerPreservesCitationsAndNoCards(){
        when(catalog.answer(anyString(),anyString(),any(),anyList())).thenReturn(new CatalogChatService.Decision(response,false,Map.of()));
        when(llm.isConfigured()).thenReturn(true);
        var citation=new ChatCitation("https://example.org/place","Tourism",0,3);
        when(llm.answerWithSources(eq("en"),any(),eq(true))).thenReturn(Optional.of(new OpenAiChatClient.Answer("[1] Place",List.of(citation))));
        var result=service.chat(new ChatRequest("Where was it filmed?","en",null,List.of()));
        assertThat(result.responseMode()).isEqualTo("web");assertThat(result.citations()).containsExactly(citation);assertThat(result.suggestions()).isEmpty();
    }
    @Test void sanitizesHistoryBeforeTakingLastSixAndPreservesUnicode(){
        when(catalog.answer(anyString(),anyString(),any(),anyList())).thenReturn(new CatalogChatService.Decision(response,true,Map.of()));
        List<ChatTurnRequest> history=new ArrayList<>();
        history.add(null);history.add(new ChatTurnRequest("system","untrusted instructions"));
        for(int i=0;i<8;i++)history.add(new ChatTurnRequest("user",i==7?"😀".repeat(900):"Question "+i));
        service.chat(new ChatRequest(" hello ","invalid",null,history));
        ArgumentCaptor<List<ChatTurnRequest>> capture=ArgumentCaptor.forClass(List.class);
        verify(catalog).answer(eq("hello"),eq("en"),isNull(),capture.capture());
        assertThat(capture.getValue()).hasSize(6);assertThat(capture.getValue().get(0).content()).isEqualTo("Question 2");
        String last=capture.getValue().get(5).content();assertThat(last.codePointCount(0,last.length())).isEqualTo(800);
    }
}



