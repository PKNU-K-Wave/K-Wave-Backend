package com.init.kwave.chat;

import com.init.kwave.chat.dto.ChatContextRequest;
import com.init.kwave.chat.dto.ChatResponse;
import com.init.kwave.chat.service.FoodSceneChatService;
import com.init.kwave.foodscene.dto.FoodVideoResponse;
import com.init.kwave.foodscene.dto.VideoFoodResponse;
import com.init.kwave.foodscene.service.FoodSceneService;
import com.init.kwave.foodscene.service.FoodSceneService.SceneLink;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// 작품 속 음식 질문을 저장된 연결과 장면으로만 답하는지 확인한다 (#127)
class FoodSceneChatServiceTest {

    private static final int PARASITE = 419;
    private static final int GOBLIN = 500;
    private static final int JJAPAGURI = 2051;
    private static final int JAJANGMYEON = 2031;

    private final FoodSceneService foodScenes = mock(FoodSceneService.class);
    private final FoodSceneChatService service = new FoodSceneChatService(foodScenes);

    @BeforeEach
    void setUp() {
        when(foodScenes.allScenes(anyString())).thenReturn(List.of(
                new SceneLink(1, PARASITE, JJAPAGURI, "Yeon-gyo asks for Jjapaguri", "en"),
                new SceneLink(2, GOBLIN, JAJANGMYEON, "Jajangmyeon scene", "en")));
        when(foodScenes.titles(anyCollection(), eq("en"))).thenReturn(Map.of(
                PARASITE, "Parasite", GOBLIN, "Goblin", JJAPAGURI, "Jjapaguri", JAJANGMYEON, "Jajangmyeon"));
        when(foodScenes.titles(anyCollection(), eq("ko"))).thenReturn(Map.of(
                PARASITE, "기생충", GOBLIN, "도깨비", JJAPAGURI, "짜파구리", JAJANGMYEON, "짜장면"));
        when(foodScenes.foodsOfVideo(eq(PARASITE), anyString())).thenReturn(List.of(
                new VideoFoodResponse(JJAPAGURI, JJAPAGURI, "Jjapaguri", "짜파구리", "img", "Yeon-gyo asks for Jjapaguri", "en")));
        when(foodScenes.videosOfFood(eq(JAJANGMYEON), anyString())).thenReturn(List.of(
                new FoodVideoResponse(GOBLIN, "DRAMA", "Goblin", 2016, "poster", "Jajangmyeon scene", "en")));
    }

    @Test
    void 작품_이름과_음식을_물으면_그_작품에_나온_음식과_장면으로_답한다() {
        ChatResponse response = service.answer("기생충에 나온 음식 뭐야?", "en", null).orElseThrow();

        assertThat(response.answer()).contains("Parasite", "Jjapaguri", "Yeon-gyo asks for Jjapaguri");
        assertThat(response.suggestions()).extracting(RecommendationResponse::id).containsExactly("food-" + JJAPAGURI);
        assertThat(response.responseMode()).isEqualTo("catalog");
    }

    @Test
    void 작품_상세에서_연_대화는_이름이_없어도_그_작품의_음식으로_답한다() {
        ChatContextRequest context = new ChatContextRequest("movie", PARASITE, PARASITE, "Parasite");

        ChatResponse response = service.answer("What food do they eat in this?", "en", context).orElseThrow();

        assertThat(response.suggestions()).extracting(RecommendationResponse::contentType).containsExactly("food");
    }

    @Test
    void 음식_이름과_작품을_물으면_그_음식이_나온_작품으로_답한다() {
        ChatResponse response = service.answer("짜장면 나오는 드라마 알려줘", "en", null).orElseThrow();

        assertThat(response.answer()).contains("Jajangmyeon", "Goblin (2016)", "Jajangmyeon scene");
        assertThat(response.suggestions()).extracting(RecommendationResponse::id, RecommendationResponse::contentType)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("video-" + GOBLIN, "drama"));
    }

    @Test
    void 음식_상세에서_연_대화는_작품을_물으면_그_음식이_나온_작품으로_답한다() {
        ChatContextRequest context = new ChatContextRequest("food", JAJANGMYEON, JAJANGMYEON, "Jajangmyeon");

        ChatResponse response = service.answer("Which dramas feature this?", "en", context).orElseThrow();

        assertThat(response.suggestions()).extracting(RecommendationResponse::contentId).containsExactly(GOBLIN);
    }

    @Test
    void 연결이_없는_작품이면_없다고_답하고_지어내지_않는다() {
        ChatContextRequest context = new ChatContextRequest("drama", 777, 777, "Unknown");
        when(foodScenes.titles(eq(List.of(777)), anyString())).thenReturn(Map.of(777, "Unknown Drama"));
        when(foodScenes.foodsOfVideo(eq(777), anyString())).thenReturn(List.of());

        ChatResponse response = service.answer("What food appears here?", "en", context).orElseThrow();

        assertThat(response.answer()).contains("No food scene is recorded for Unknown Drama");
        assertThat(response.suggestions()).isEmpty();
    }

    @Test
    void 작품_속_음식_질문이_아니면_다른_답변_경로로_넘긴다() {
        assertThat(service.answer("recommend a romance drama", "en", null)).isEmpty();
        assertThat(service.answer("ingredients of kimchi", "en", null)).isEmpty();
        assertThat(service.answer("hello", "en", new ChatContextRequest("movie", PARASITE, PARASITE, "Parasite"))).isEmpty();
    }

    @Test
    void 일본어_질문도_작품_이름을_한국어나_요청_언어로_찾는다() {
        when(foodScenes.titles(anyCollection(), eq("ja"))).thenReturn(Map.of(PARASITE, "パラサイト 半地下の家族"));

        Optional<ChatResponse> response = service.answer("パラサイト 半地下の家族に出てくる料理は？", "ja", null);

        assertThat(response).isPresent();
        assertThat(response.get().answer()).startsWith("『パラサイト 半地下の家族』に登場する料理：");
        assertThat(Set.copyOf(response.get().suggestions().stream().map(RecommendationResponse::contentId).toList()))
                .containsExactly(JJAPAGURI);
    }
}
