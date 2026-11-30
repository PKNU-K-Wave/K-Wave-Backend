package com.init.kwave.chat.service;

import com.init.kwave.chat.client.OpenAiChatClient;
import com.init.kwave.chat.client.GeminiChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import com.init.kwave.chat.dto.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ChatService {
    private final CatalogChatService catalog;
    private final OpenAiChatClient llm;
    private final GroundedDiscoveryService discovery;
    private final FoodSceneChatService foodScenes;
    @Autowired(required = false)
    private GeminiChatClient gemini;

    public ChatResponse chat(ChatRequest request) {
        if (request == null || request.message() == null || request.message().isBlank() || request.message().length() > 800)
            throw new IllegalArgumentException("Message must contain 1 to 800 characters.");
        String language = Set.of("en", "zh", "ja").contains(Objects.toString(request.language(), "")) ? request.language() : "en";
        List<ChatTurnRequest> valid = request.history() == null ? List.of() : request.history().stream()
                .filter(turn -> turn != null && Set.of("user", "assistant").contains(Objects.toString(turn.role(), "")) && turn.content() != null)
                .map(turn -> new ChatTurnRequest(turn.role(), limit(turn.content(), 800))).toList();
        List<ChatTurnRequest> history = valid.subList(Math.max(0, valid.size() - 6), valid.size());
        String message = followup(request.message().strip(), history);
        // 작품 속 음식 질문은 음식 문맥을 지우기 전에 먼저 본다 ("이 음식 나온 드라마"는 드라마 단어가 있어도 음식 문맥이 필요)
        Optional<ChatResponse> foodScene = foodScenes.answer(message, language, request.context());
        if (foodScene.isPresent()) return enrich(language, message, foodScene.get());
        ChatContextRequest context=request.context();
        CatalogIntent intent=CatalogIntent.parse(message);
        if(context!=null&&Set.of("food","recipe").contains(Objects.toString(context.contentType(),""))&&
                (intent.domain()!=null||!intent.genres().isEmpty()||Set.of(CatalogIntent.Kind.CAST,CatalogIntent.Kind.DIRECTOR,CatalogIntent.Kind.OST,CatalogIntent.Kind.MEMBERS,CatalogIntent.Kind.AGENCY,CatalogIntent.Kind.GENERATION,CatalogIntent.Kind.EPISODES,CatalogIntent.Kind.RATING).contains(intent.kind())))context=null;
        Optional<ChatResponse> grounded = discovery.answer(message, language, context);
        if (grounded.isPresent()) return enrich(language, message, grounded.get());
        CatalogChatService.Decision decision = catalog.answer(message, language, context, history);
        if (decision.complete() || !llm.isConfigured()) return enrich(language, message, decision.response());
        // Optional provider only for questions the database guide cannot answer. A missing key stays free.
        Map<String,Object> evidence = Map.of("message",message,"history",history,
                "catalogResults",decision.response().suggestions(),"details",decision.evidence());
        boolean web = ChatQueryPolicy.requiresWeb(message,history) || CatalogIntent.parse(message).kind() == CatalogIntent.Kind.AVAILABILITY;
        Optional<OpenAiChatClient.Answer> answer = llm.answerWithSources(language,evidence,web);
        if (answer.isEmpty()) return decision.response();
        var value = answer.get();
        return new ChatResponse(value.text(),web ? List.of() : decision.response().suggestions(),
                value.citations().isEmpty() ? "llm" : "web",value.citations());
    }
    private ChatResponse enrich(String language, String message, ChatResponse retrieved) {
        if (gemini == null || ChatQueryPolicy.requiresWeb(message, List.of())) return retrieved;
        return gemini.answer(language, message, retrieved)
                .map(text -> new ChatResponse(text, retrieved.suggestions(), "llm", retrieved.citations()))
                .orElse(retrieved);
    }
    private static String limit(String value,int points) {
        return value.codePointCount(0,value.length()) <= points ? value : value.substring(0,value.offsetByCodePoints(0,points));
    }
    private static String followup(String message,List<ChatTurnRequest> history) {
        if(message.length()>60)return message;
        CatalogIntent current=CatalogIntent.parse(message);
        if(current.deictic()||!current.query().isBlank()&&current.genres().isEmpty()&&current.songGenre()==null&&current.mood()==null)return message;
        ChatTurnRequest prior=null;
        for(int i=history.size()-1;i>=0;i--)if("user".equals(history.get(i).role())){prior=history.get(i);break;}
        if(prior==null)return message;
        CatalogIntent previous=CatalogIntent.parse(prior.content());
        if(previous.kind()!=CatalogIntent.Kind.RECOMMEND)return message;
        if(current.domain()!=null&&previous.domain()==null)return "recommend "+message;
        if(current.domain()==null&&previous.domain()!=null&&!current.genres().isEmpty()) {
            String category=switch(previous.domain()){case "song"->"music";case "idol"->"artist";default->"DRAMA".equals(previous.videoType())?"drama":"MOVIE".equals(previous.videoType())?"movie":"video";};
            return "recommend "+message+" "+category;
        }
        return message;
    }
}





