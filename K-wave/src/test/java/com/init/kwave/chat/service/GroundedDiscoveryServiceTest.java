package com.init.kwave.chat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.chat.dto.*;
import com.init.kwave.food.dto.*;
import com.init.kwave.food.service.*;
import com.init.kwave.song.service.SongService;
import com.init.kwave.trend.dto.*;
import com.init.kwave.trend.service.*;
import com.init.kwave.video.dto.VideoResponse;
import com.init.kwave.video.service.VideoService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class GroundedDiscoveryServiceTest {
    LocalSemanticSearch semantic=mock(LocalSemanticSearch.class);
    VideoService videos=mock(VideoService.class);SongService songs=mock(SongService.class);ArtistService artists=mock(ArtistService.class);
    FoodService foods=mock(FoodService.class);RecipeService recipes=mock(RecipeService.class);
    TrendService trends=mock(TrendService.class);TrendItemService items=mock(TrendItemService.class);
    GroundedDiscoveryService service=new GroundedDiscoveryService(semantic,videos,songs,artists,foods,recipes,trends,items);
    ObjectMapper mapper=new ObjectMapper().findAndRegisterModules();
    <T>T dto(String json,Class<T> type)throws Exception{return mapper.readValue(json,type);}
    @Test void preservesExistingFactsAndDoesNotMisrouteFoodMovies() {
        assertThat(service.answer("Who directed this movie?","en",new ChatContextRequest("movie",1,1,"untrusted"))).isEmpty();
        var result=service.answer("recommend a movie about cooking","en",null);
        result.ifPresent(response->assertThat(response.suggestions()).noneMatch(card->Set.of("food","recipe").contains(card.contentType())));
        verifyNoInteractions(foods,recipes,trends);
    }
    @Test void quotedTitlesAreNotOverriddenByEmbeddingSearch() {
        assertThat(service.answer("recommend a movie like \"Parasite\"","en",null)).isEmpty();
        assertThat(service.answer("recommend movie \"Heartwarming\"","en",null)).isEmpty();
        verifyNoInteractions(semantic);
    }
    @Test void lowConfidenceSubjectiveRequestAsksForUsefulClarification() {
        var response=service.answer("recommend a heartwarming movie","en",null).orElseThrow();
        assertThat(response.answer()).contains("Which genre");assertThat(response.suggestions()).isEmpty();
    }
    @Test void foodContextUsesDatabaseIdNotClientTitleAndCleansMarkup()throws Exception {
        when(foods.getFood(12,"en")).thenReturn(dto("{\"foodId\":12,\"name\":\"Kimchi\",\"ingredients\":\"Cabbage&lt;br&gt;Salt\"}",FoodDetailResponse.class));
        var result=service.answer("ingredients of this food","en",new ChatContextRequest("food",12,12,"Fake dish with gold")).orElseThrow();
        assertThat(result.answer()).contains("Cabbage\nSalt").doesNotContain("Fake","<br>");assertThat(result.suggestions().get(0).id()).isEqualTo("food-12");
    }
    @Test void greetingsDoNotRepeatFoodOrRecipeFacts() {
        assertThat(service.answer("hello","en",new ChatContextRequest("recipe",7,12,null))).isEmpty();
        verifyNoInteractions(foods,recipes,trends,semantic);
    }
    @Test void newlyNamedDishOverridesStaleFoodContext()throws Exception {
        when(foods.getFoods(any(),any(),eq("en"))).thenReturn(new PageImpl<>(List.of(dto("{\"foodId\":22,\"name\":\"Bibimbap\"}",FoodResponse.class))));
        when(foods.getFood(22,"en")).thenReturn(dto("{\"foodId\":22,\"name\":\"Bibimbap\",\"ingredients\":\"Rice\"}",FoodDetailResponse.class));
        var result=service.answer("ingredients of bibimbap","en",new ChatContextRequest("food",12,12,"Kimchi")).orElseThrow();
        assertThat(result.answer()).contains("Bibimbap","Rice").doesNotContain("Kimchi");verify(foods,never()).getFood(12,"en");
    }
    @Test void multipleRecipesAskForChoiceAndPreserveRecipeAndFoodIds()throws Exception {
        when(foods.getFood(12,"ja")).thenReturn(dto("{\"foodId\":12,\"name\":\"キムチ\",\"recipes\":[{\"recipeId\":7,\"foodId\":12,\"name\":\"Recipe A\"},{\"recipeId\":8,\"foodId\":12,\"name\":\"Recipe B\"}]}",FoodDetailResponse.class));
        var result=service.answer("レシピを教えて","ja",new ChatContextRequest("food",12,12,null)).orElseThrow();
        assertThat(result.answer()).contains("選んで");assertThat(result.suggestions()).hasSize(2);
        assertThat(result.suggestions().get(0).contentType()).isEqualTo("recipe");assertThat(result.suggestions().get(0).domainId()).isEqualTo(7);assertThat(result.suggestions().get(0).contentId()).isEqualTo(12);
        verifyNoInteractions(recipes);
    }
    @Test void recipeContextReturnsStoredStepsAndSourceWithoutClaimingTranslation()throws Exception {
        when(recipes.getRecipe(7,"en")).thenReturn(dto("{\"recipeId\":7,\"foodId\":12,\"name\":\"김치\",\"ingredients\":\"배추<br>소금\",\"steps\":[{\"order\":1,\"description\":\"씻는다\"}]}",RecipeDetailResponse.class));
        var result=service.answer("how do I cook this?","en",new ChatContextRequest("recipe",7,12,"Fake")).orElseThrow();
        assertThat(result.answer()).contains("Korean","Food and Drug Safety","배추\n소금","1. 씻는다").doesNotContain("Fake");verifyNoInteractions(foods);
    }
    @Test void recipeContextRequestsSelectedLanguage()throws Exception {
        when(recipes.getRecipe(8,"ja")).thenReturn(dto("{\"recipeId\":8,\"foodId\":12,\"name\":\"Translated recipe\",\"ingredients\":\"Translated ingredients\",\"resolvedLanguage\":\"ja\",\"steps\":[{\"order\":1,\"description\":\"Translated step\"}]}",RecipeDetailResponse.class));
        var result=service.answer("how do I cook this?","ja",new ChatContextRequest("recipe",8,12,null)).orElseThrow();
        assertThat(result.answer()).contains("Translated recipe","Translated ingredients","Translated step");
        verify(recipes).getRecipe(8,"ja");
        verify(recipes,never()).getRecipe(8);
    }
    @Test void allergiesNeverGetSafetyGuarantees() {
        var result=service.answer("Is this food safe for my allergy?","en",null).orElseThrow();assertThat(result.answer()).contains("cannot guarantee");verifyNoInteractions(foods,recipes,semantic);
    }
    @Test void foodNameMatchIsBoundedAndDoesNotMatchSubstring() {
        assertThat(GroundedDiscoveryService.containsName("ingredients of kimchi","Kimchi")).isTrue();assertThat(GroundedDiscoveryService.containsName("kimchicken","Kimchi")).isFalse();
    }
    @Test void noPorkRejectsUnknownAndTrueLabelsAndCachesFoodSnapshot()throws Exception {
        var safe=dto("{\"foodId\":1,\"name\":\"A\",\"containsPork\":false}",FoodResponse.class);
        var unknown=dto("{\"foodId\":2,\"name\":\"B\"}",FoodResponse.class);
        var pork=dto("{\"foodId\":3,\"name\":\"C\",\"containsPork\":true}",FoodResponse.class);
        when(foods.getFoods(any(),any(),eq("en"))).thenReturn(new PageImpl<>(List.of(safe,unknown,pork)));
        var result=service.answer("recommend food without pork","en",null).orElseThrow();assertThat(result.suggestions()).extracting(c->c.domainId()).containsExactly(1);
        service.answer("recommend food without pork","en",null);verify(foods,times(1)).getFoods(any(),any(),eq("en"));
    }
    @Test void veganNeverUsesVegetarianAsProof()throws Exception {
        var result=service.answer("recommend vegan food","en",null).orElseThrow();assertThat(result.answer()).contains("do not establish");assertThat(result.suggestions()).isEmpty();
    }
    @Test void trendQuestionsOnlyUsePublishedStoredItemsAndValidCitationOffsets()throws Exception {
        var data=dto("{\"songs\":{\"entries\":[]},\"netflix\":{\"entries\":[]},\"items\":[{\"trendItemId\":1,\"name\":\"😀 Mochi\",\"description\":\"Recorded source\",\"badge\":\"RISING\",\"status\":\"ACTIVE\"},{\"trendItemId\":2,\"name\":\"Unknown\",\"status\":\"ACTIVE\"}],\"pastItems\":[]}",TrendsResponse.class);
        when(trends.getTrends("en")).thenReturn(data);when(items.getItem(1,"en")).thenReturn(dto("{\"referenceUrl\":\"https://example.org/article\"}",TrendItemDetailResponse.class));
        var result=service.answer("what is trending in Korea?","en",null).orElseThrow();assertThat(result.answer()).contains("weekly","😀 Mochi").doesNotContain("Unknown");
        var cite=result.citations().get(0);int start=result.answer().offsetByCodePoints(0,cite.startIndex()),end=result.answer().offsetByCodePoints(0,cite.endIndex());assertThat(result.answer().substring(start,end)).isEqualTo("[1]");
    }
    @Test void chartQuestionsShowStoredPeriodAndDoNotClaimRealtime()throws Exception {
        when(trends.getTrends("en")).thenReturn(dto("{\"songs\":{\"periodEnd\":\"2026-11-18\",\"entries\":[{\"rank\":1,\"title\":\"Track\",\"externalUrl\":\"javascript:alert(1)\"}]},\"netflix\":{\"entries\":[]},\"items\":[],\"pastItems\":[]}",TrendsResponse.class));
        var result=service.answer("trending songs now","en",null).orElseThrow();assertThat(result.answer()).contains("2026-11-18","not a live ranking","Track");assertThat(result.citations()).isEmpty();
    }
    @Test void semanticMatchesAreRehydratedAndStaleFiltersNeverLeak()throws Exception {
        var doc=new LocalSemanticSearch.Document("en","movie",1,1,"Stale title","Stale description",List.of("ROMANCE"),null,null,null,new double[]{1,0});
        when(semantic.search(anyString(),eq("en"),any())).thenReturn(List.of(new LocalSemanticSearch.Hit(doc,.9)));
        when(videos.getVideo(1,"en")).thenReturn(dto("{\"contentId\":1,\"title\":\"Current title\",\"type\":\"MOVIE\",\"genreCodes\":[\"HORROR\"],\"genres\":[\"Horror\"]}",VideoResponse.class));
        assertThat(service.answer("recommend romance movie without horror","en",null)).isEmpty();
    }

    // "Recommend a Korean dish"처럼 일반 음식 단어로 추천을 부탁하면 음식 추천으로 답한다
    @Test void dishRecommendationsUseStoredFoods()throws Exception {
        FoodResponse kimchi=dto("{\"foodId\":12,\"name\":\"Kimchi\",\"isVegetarian\":true,\"spiceLevel\":2}",FoodResponse.class);
        FoodResponse bibimbap=dto("{\"foodId\":13,\"name\":\"Bibimbap\",\"isVegetarian\":false,\"spiceLevel\":1}",FoodResponse.class);
        when(foods.getFoods(any(),any(),eq("en"))).thenReturn(new PageImpl<>(List.of(kimchi,bibimbap)));
        for(String question:List.of("Recommend a Korean dish","Can you suggest a Korean meal?")){
            var result=service.answer(question,"en",null).orElseThrow();
            assertThat(result.suggestions()).extracting(card->card.id()).contains("food-12","food-13");
        }
    }

    // "뭐 먹지?" · "吃什么" 같은 구문은 추천 단어가 없어도 음식 질문이다
    @Test void whatShouldIEatPhrasesAreFoodQuestions()throws Exception {
        FoodResponse kimchi=dto("{\"foodId\":12,\"name\":\"Kimchi\",\"isVegetarian\":true,\"spiceLevel\":2}",FoodResponse.class);
        when(foods.getFoods(any(),any(),anyString())).thenReturn(new PageImpl<>(List.of(kimchi)));
        for(String question:List.of("What should I eat tonight?","오늘 뭐 먹지?","今天吃什么","何を食べればいい？"))
            assertThat(service.answer(question,"en",null).orElseThrow().suggestions()).as(question).extracting(card->card.id()).contains("food-12");
    }

    // 작품 질문에 eat 이 들어 있어도 음식 길로 가지 않는다
    @Test void titlesWithEatAreNotTreatedAsFoodRequests() {
        assertThat(service.answer("Who is in Let's Eat?","en",null)).isEmpty();
        verifyNoInteractions(foods,recipes);
    }
}
