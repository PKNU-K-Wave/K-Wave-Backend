package com.init.kwave.recommendation;

import com.init.kwave.favorite.entity.Favorite;
import com.init.kwave.favorite.repository.FavoriteRepository;
import com.init.kwave.foodscene.service.FoodSceneService;
import com.init.kwave.foodscene.service.FoodSceneService.SceneLink;
import com.init.kwave.recommendation.dto.PersonalRecommendationResponse;
import com.init.kwave.recommendation.personal.CandidateSource;
import com.init.kwave.recommendation.personal.PersonalRecommendationService;
import com.init.kwave.recommendation.personal.RecommendationCandidate;
import com.init.kwave.recommendation.personal.RecommendationComposer.RecommendedItem;
import com.init.kwave.recommendation.personal.RecommendationType;
import com.init.kwave.recommendation.personal.RecommendationWeights;
import com.init.kwave.recommendation.personal.RecommendationWeights.DomainWeights;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// 작품 속 음식 연결로 "찜한 음식이 나온 작품", "찜한 작품에 나온 음식"을 추천 맨 앞에 붙이는지 확인한다 (#127)
class PersonalRecommendationLinkTest {

    private static final int USER_ID = 7;
    // 영화 1~20 로맨스, 21~40 공포 / 음식 901~905 면, 906~910 국
    private static final int FOOD_NOODLE = 901;
    private static final int FOOD_SOUP = 906;

    private final FavoriteRepository favoriteRepository = mock(FavoriteRepository.class);
    private final FoodSceneService foodSceneService = mock(FoodSceneService.class);
    private PersonalRecommendationService service;

    @BeforeEach
    void setUp() {
        List<RecommendationCandidate> movies = new ArrayList<>();
        for (int i = 1; i <= 40; i++) {
            movies.add(new RecommendationCandidate(i, Map.of(i <= 20 ? "ROMANCE" : "HORROR", 1.0), 0.5, 0.5, 100 - i, null));
        }
        List<RecommendationCandidate> foods = new ArrayList<>();
        for (int i = 901; i <= 910; i++) {
            foods.add(new RecommendationCandidate(i, Map.of(i <= 905 ? "NOODLE" : "SOUP", 1.0), 0.5, 0, 1000 - i, null));
        }
        service = new PersonalRecommendationService(favoriteRepository,
                List.of(new FakeSource(RecommendationType.MOVIE, movies, RecommendationWeights.VIDEO),
                        new FakeSource(RecommendationType.FOOD, foods, RecommendationWeights.FOOD)),
                foodSceneService);
        when(foodSceneService.titles(anyCollection(), anyString())).thenReturn(Map.of());
    }

    @Test
    void 찜한_음식이_나온_작품을_영화_추천_맨_앞에_이유와_장면을_붙여_둔다() {
        when(favoriteRepository.findByUserId(USER_ID)).thenReturn(List.of(favorite(1), favorite(FOOD_NOODLE)));
        when(foodSceneService.scenesOfFoods(anyCollection(), anyString())).thenReturn(List.of(
                new SceneLink(10, 35, FOOD_NOODLE, "짜장면을 먹는 장면", "ko"),
                new SceneLink(11, 1, FOOD_NOODLE, "이미 찜한 작품", "ko")));
        when(foodSceneService.titles(anyCollection(), anyString())).thenReturn(Map.of(FOOD_NOODLE, "짜장면"));

        List<PersonalRecommendationResponse> page = service.recommend(USER_ID, RecommendationType.MOVIE, 0, 50, "ko").getContent();

        PersonalRecommendationResponse first = page.get(0);
        assertThat(first.contentId()).isEqualTo(35);
        assertThat(first.reason()).isEqualTo("FROM_FOOD");
        assertThat(first.reasonContentId()).isEqualTo(FOOD_NOODLE);
        assertThat(first.reasonTitle()).isEqualTo("짜장면");
        assertThat(first.reasonScene()).isEqualTo("짜장면을 먹는 장면");
        // 이미 찜한 작품은 빠지고, 앞에 붙인 작품은 뒤에서 다시 나오지 않는다
        assertThat(page).extracting(PersonalRecommendationResponse::contentId).doesNotContain(1);
        assertThat(page).filteredOn(r -> r.contentId() == 35).hasSize(1);
        // 그 뒤는 기존 취향 추천 (찜한 로맨스)
        assertThat(page.get(1).reason()).isEqualTo("TASTE");
        assertThat(page.get(1).reasonContentId()).isNull();
    }

    @Test
    void 음식_연결이_없으면_기존_영화_추천과_같다() {
        when(favoriteRepository.findByUserId(USER_ID)).thenReturn(List.of(favorite(1), favorite(2)));
        when(foodSceneService.scenesOfFoods(anyCollection(), anyString())).thenReturn(List.of());

        List<PersonalRecommendationResponse> page = service.recommend(USER_ID, RecommendationType.MOVIE, 0, 20, "ko").getContent();

        assertThat(page).extracting(PersonalRecommendationResponse::reason).doesNotContain("FROM_FOOD", "FROM_VIDEO");
        assertThat(page.get(0).reason()).isEqualTo("TASTE");
    }

    @Test
    void 음식_추천은_찜한_작품에_나온_음식이_먼저이고_나머지는_찜한_음식_분류_취향이다() {
        when(favoriteRepository.findByUserId(USER_ID)).thenReturn(List.of(favorite(5), favorite(FOOD_SOUP)));
        when(foodSceneService.scenesOfVideos(anyCollection(), anyString())).thenReturn(List.of(
                new SceneLink(20, 5, 903, "라면 먹고 갈래요 장면", "en"),
                new SceneLink(21, 5, FOOD_SOUP, "이미 찜한 음식", "en")));
        when(foodSceneService.titles(anyCollection(), anyString())).thenReturn(Map.of(5, "Spring Day"));

        List<PersonalRecommendationResponse> page = service.recommend(USER_ID, RecommendationType.FOOD, 0, 10, "en").getContent();

        assertThat(page.get(0).contentId()).isEqualTo(903);
        assertThat(page.get(0).reason()).isEqualTo("FROM_VIDEO");
        assertThat(page.get(0).reasonTitle()).isEqualTo("Spring Day");
        assertThat(page.get(0).reasonScene()).isEqualTo("라면 먹고 갈래요 장면");
        assertThat(page).extracting(PersonalRecommendationResponse::contentId).doesNotContain(FOOD_SOUP);
        // 찜한 음식이 국이라 연결 다음 자리는 국 분류 취향
        assertThat(page.get(1).reason()).isEqualTo("TASTE");
        assertThat(page.get(1).reasonGenre()).isEqualTo("SOUP");
    }

    @Test
    void 연결된_찜이_많은_작품이_앞에_온다() {
        when(favoriteRepository.findByUserId(USER_ID)).thenReturn(List.of(favorite(FOOD_NOODLE), favorite(FOOD_SOUP)));
        when(foodSceneService.scenesOfFoods(anyCollection(), anyString())).thenReturn(List.of(
                new SceneLink(30, 10, FOOD_NOODLE, "면 장면", "ko"),
                new SceneLink(31, 30, FOOD_NOODLE, "면 장면", "ko"),
                new SceneLink(32, 30, FOOD_SOUP, "국 장면", "ko")));

        List<PersonalRecommendationResponse> page = service.recommend(USER_ID, RecommendationType.MOVIE, 0, 5, "ko").getContent();

        assertThat(page).extracting(PersonalRecommendationResponse::contentId).startsWith(30, 10);
        // 영화 찜이 없어도 연결 추천 뒤는 인기순
        assertThat(page.get(2).reason()).isEqualTo("POPULAR");
    }

    private static Favorite favorite(int contentId) {
        return Favorite.builder()
                .userId(USER_ID)
                .contentId(contentId)
                .createdAt(LocalDateTime.of(2026, 1, 1, 0, 0).plusMinutes(contentId))
                .build();
    }

    // DB 없이 서비스 흐름만 확인하는 가짜 후보 공급자
    private record FakeSource(RecommendationType type, List<RecommendationCandidate> candidates,
                              DomainWeights domainWeights) implements CandidateSource {

        @Override
        public boolean supports(RecommendationType requested) {
            return requested == type;
        }

        @Override
        public List<RecommendationCandidate> loadCandidates(RecommendationType requested) {
            return candidates;
        }

        @Override
        public DomainWeights weights() {
            return domainWeights;
        }

        @Override
        public List<PersonalRecommendationResponse> toResponses(
                List<RecommendedItem> items, RecommendationType requested, String language) {
            return items.stream()
                    .map(i -> PersonalRecommendationResponse.of(i, requested, "title-" + i.candidate().contentId(),
                            null, null, List.copyOf(i.candidate().genres().keySet())))
                    .toList();
        }
    }
}
