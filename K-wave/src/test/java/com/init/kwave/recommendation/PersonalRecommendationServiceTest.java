package com.init.kwave.recommendation;

import com.init.kwave.favorite.entity.Favorite;
import com.init.kwave.favorite.repository.FavoriteRepository;
import com.init.kwave.foodscene.service.FoodSceneService;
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
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PersonalRecommendationServiceTest {

    private static final int USER_ID = 7;

    @Mock
    private FavoriteRepository favoriteRepository;

    @Mock
    private FoodSceneService foodSceneService;

    private PersonalRecommendationService service;

    @BeforeEach
    void setUp() {
        // 영화 후보: 1~20 로맨스, 21~40 공포, 41~60 액션
        List<RecommendationCandidate> movies = new ArrayList<>();
        for (int i = 1; i <= 60; i++) {
            String genre = i <= 20 ? "ROMANCE" : i <= 40 ? "HORROR" : "ACTION";
            movies.add(new RecommendationCandidate(i, Map.of(genre, 1.0), 0.5, 0.5, 100 - i, null));
        }
        service = new PersonalRecommendationService(favoriteRepository, List.of(new FakeMovieSource(movies)), foodSceneService);
    }

    @Test
    void 찜한_작품은_추천에서_빠진다() {
        when(favoriteRepository.findByUserId(USER_ID)).thenReturn(List.of(favorite(1), favorite(2), favorite(21)));

        Page<PersonalRecommendationResponse> page = service.recommend(USER_ID, RecommendationType.MOVIE, 0, 50, "ko");

        assertThat(page.getContent()).extracting(PersonalRecommendationResponse::contentId)
                .doesNotContain(1, 2, 21);
    }

    @Test
    void 다른_타입의_찜은_취향에_섞이지_않는다() {
        // 999 는 영화 후보에 없는 콘텐츠(예: 곡)라 무시되고, 찜이 없는 것과 같다
        when(favoriteRepository.findByUserId(USER_ID)).thenReturn(List.of(favorite(999)));

        Page<PersonalRecommendationResponse> page = service.recommend(USER_ID, RecommendationType.MOVIE, 0, 10, "ko");

        assertThat(page.getContent()).allMatch(r -> r.reason().equals("POPULAR"));
    }

    @Test
    void 찜이_없으면_인기순이다() {
        when(favoriteRepository.findByUserId(USER_ID)).thenReturn(List.of());

        Page<PersonalRecommendationResponse> page = service.recommend(USER_ID, RecommendationType.MOVIE, 0, 3, "ko");

        assertThat(page.getContent()).extracting(PersonalRecommendationResponse::contentId).containsExactly(1, 2, 3);
        assertThat(page.getContent()).allMatch(r -> r.reason().equals("POPULAR"));
    }

    @Test
    void 찜한_장르_위주로_추천하고_이유를_붙인다() {
        when(favoriteRepository.findByUserId(USER_ID)).thenReturn(List.of(
                favorite(1), favorite(2), favorite(3), favorite(4), favorite(5), favorite(6)));

        Page<PersonalRecommendationResponse> page = service.recommend(USER_ID, RecommendationType.MOVIE, 0, 10, "ko");

        assertThat(page.getContent()).filteredOn(r -> r.reason().equals("TASTE"))
                .hasSize(8)
                .allMatch(r -> "ROMANCE".equals(r.reasonGenre()));
        assertThat(page.getContent()).filteredOn(r -> r.reason().equals("EXPLORE")).hasSize(2);
    }

    @Test
    void 페이지를_넘기면_다음_추천이_나오고_범위_밖이면_비어_있다() {
        when(favoriteRepository.findByUserId(USER_ID)).thenReturn(List.of());

        Page<PersonalRecommendationResponse> second = service.recommend(USER_ID, RecommendationType.MOVIE, 1, 10, "ko");
        Page<PersonalRecommendationResponse> beyond = service.recommend(USER_ID, RecommendationType.MOVIE, 9, 10, "ko");

        assertThat(second.getContent()).extracting(PersonalRecommendationResponse::contentId).startsWith(11);
        assertThat(second.getTotalElements()).isEqualTo(60);
        assertThat(beyond.getContent()).isEmpty();
    }

    @Test
    void 처리할_수_없는_타입이면_400이다() {
        assertThatThrownBy(() -> service.recommend(USER_ID, RecommendationType.SONG, 0, 10, "ko"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RecommendationType.from("recipe"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Favorite favorite(int contentId) {
        return Favorite.builder()
                .userId(USER_ID)
                .contentId(contentId)
                .createdAt(LocalDateTime.of(2026, 1, 1, 0, 0).plusMinutes(contentId))
                .build();
    }

    // 영화만 다루는 가짜 후보 공급자 (DB 없이 서비스 흐름만 확인)
    private record FakeMovieSource(List<RecommendationCandidate> movies) implements CandidateSource {

        @Override
        public boolean supports(RecommendationType type) {
            return type == RecommendationType.MOVIE;
        }

        @Override
        public List<RecommendationCandidate> loadCandidates(RecommendationType type) {
            return movies;
        }

        @Override
        public DomainWeights weights() {
            return RecommendationWeights.VIDEO;
        }

        @Override
        public List<PersonalRecommendationResponse> toResponses(
                List<RecommendedItem> items, RecommendationType type, String language) {
            return items.stream()
                    .map(i -> PersonalRecommendationResponse.of(i, type, "title-" + i.candidate().contentId(),
                            null, null, List.copyOf(i.candidate().genres().keySet())))
                    .toList();
        }
    }
}
