package com.init.kwave.recommendation.personal;

import com.init.kwave.favorite.entity.Favorite;
import com.init.kwave.favorite.repository.FavoriteRepository;
import com.init.kwave.recommendation.dto.PersonalRecommendationResponse;
import com.init.kwave.recommendation.personal.RecommendationComposer.RecommendedItem;
import com.init.kwave.recommendation.personal.TasteCalculator.FavoriteGenres;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.init.kwave.recommendation.personal.RecommendationWeights.MAX_LIST_SIZE;
import static com.init.kwave.recommendation.personal.RecommendationWeights.MAX_SAME_GROUP_PER_PAGE;

// 로그인한 사용자의 찜으로 취향을 계산해 도메인별 추천 목록을 만든다.
// 상세페이지 연관 추천(RecommendationService)은 작품 하나 기준이고, 이쪽은 찜 전체를 합친 취향 기준이다
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PersonalRecommendationService {

    private final FavoriteRepository favoriteRepository;
    private final List<CandidateSource> candidateSources;

    public Page<PersonalRecommendationResponse> recommend(
            Integer userId, RecommendationType type, int page, int size, String language) {
        CandidateSource source = sourceOf(type);

        List<RecommendationCandidate> all = source.loadCandidates(type);
        Map<Integer, RecommendationCandidate> byContentId = all.stream()
                .collect(Collectors.toMap(RecommendationCandidate::contentId, Function.identity()));

        // 이 타입의 찜만 취향 계산에 쓴다 (영화 추천이면 찜한 영화만)
        List<Favorite> favorites = favoriteRepository.findByUserId(userId).stream()
                .filter(f -> byContentId.containsKey(f.getContentId()))
                .toList();
        Map<String, Double> taste = TasteCalculator.calculate(favorites.stream()
                .map(f -> new FavoriteGenres(byContentId.get(f.getContentId()).genres(), f.getCreatedAt()))
                .toList());

        Set<Integer> favorited = favorites.stream().map(Favorite::getContentId).collect(Collectors.toSet());
        List<RecommendationCandidate> candidates = all.stream()
                .filter(c -> !favorited.contains(c.contentId()))
                .toList();

        List<RecommendedItem> items = RecommendationComposer.compose(
                taste, favorites.size(), candidates, source.weights(), MAX_LIST_SIZE);
        if (source.spreadsGroups()) {
            items = RecommendationComposer.spreadGroups(items, size, MAX_SAME_GROUP_PER_PAGE);
        }

        int from = Math.min(page * size, items.size());
        int to = Math.min(from + size, items.size());
        List<PersonalRecommendationResponse> content = source.toResponses(items.subList(from, to), type, language);
        return new PageImpl<>(content, PageRequest.of(page, size), items.size());
    }

    private CandidateSource sourceOf(RecommendationType type) {
        return candidateSources.stream()
                .filter(s -> s.supports(type))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("아직 지원하지 않는 추천 타입입니다: " + type));
    }
}
