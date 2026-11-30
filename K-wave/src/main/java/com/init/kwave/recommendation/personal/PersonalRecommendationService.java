package com.init.kwave.recommendation.personal;

import com.init.kwave.favorite.entity.Favorite;
import com.init.kwave.favorite.repository.FavoriteRepository;
import com.init.kwave.foodscene.service.FoodSceneService;
import com.init.kwave.foodscene.service.FoodSceneService.SceneLink;
import com.init.kwave.recommendation.dto.PersonalRecommendationResponse;
import com.init.kwave.recommendation.personal.RecommendationComposer.Reason;
import com.init.kwave.recommendation.personal.RecommendationComposer.RecommendedItem;
import com.init.kwave.recommendation.personal.TasteCalculator.FavoriteGenres;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.init.kwave.recommendation.personal.RecommendationWeights.MAX_LIST_SIZE;
import static com.init.kwave.recommendation.personal.RecommendationWeights.MAX_SAME_GROUP_PER_PAGE;

// 로그인한 사용자의 찜으로 취향을 계산해 도메인별 추천 목록을 만든다.
// 상세페이지 연관 추천(RecommendationService)은 작품 하나 기준이고, 이쪽은 찜 전체를 합친 취향 기준이다.
// 작품 속 음식 연결(FOOD_IN)이 있으면 "찜한 작품에 나온 음식"(음식 추천), "찜한 음식이 나온 작품"(영화·드라마 추천)을
// 취향 목록 앞에 붙인다 (#127). 그 뒤 순서는 기존 취향·탐색·인기 그대로다
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PersonalRecommendationService {

    // 연결 추천 점수. 취향 점수(0~1)와 섞이지 않게 맨 앞 자리라는 뜻으로만 쓴다
    private static final double LINKED_SCORE = 1.0;

    private final FavoriteRepository favoriteRepository;
    private final List<CandidateSource> candidateSources;
    private final FoodSceneService foodSceneService;

    // 연결 추천 하나: 추천할 후보와 근거가 된 찜(가장 최근에 찜한 것)·장면
    private record LinkedPick(RecommendationCandidate candidate, int linkCount, Integer linkedContentId, String scene) {
    }

    public Page<PersonalRecommendationResponse> recommend(
            Integer userId, RecommendationType type, int page, int size, String language) {
        CandidateSource source = sourceOf(type);

        List<RecommendationCandidate> all = source.loadCandidates(type);
        Map<Integer, RecommendationCandidate> byContentId = all.stream()
                .collect(Collectors.toMap(RecommendationCandidate::contentId, Function.identity()));

        // 이 타입의 찜만 취향 계산에 쓴다 (영화 추천이면 찜한 영화만). 연결 추천은 다른 타입 찜도 본다
        List<Favorite> allFavorites = favoriteRepository.findByUserId(userId);
        List<Favorite> favorites = allFavorites.stream()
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

        Map<Integer, LinkedPick> linked = linkedPicks(type, allFavorites, byContentId, favorited, language);
        items = prependLinked(type, linked, items);

        int from = Math.min(page * size, items.size());
        int to = Math.min(from + size, items.size());
        List<PersonalRecommendationResponse> content = withLinks(
                source.toResponses(items.subList(from, to), type, language), linked, language);
        return new PageImpl<>(content, PageRequest.of(page, size), items.size());
    }

    // 작품 속 음식 연결로 고른 후보. 음식 추천은 찜한 영상에 나온 음식, 영화·드라마 추천은 찜한 음식이 나온 작품.
    // 이미 찜한 것은 빼고, 연결된 찜이 많은 순 → 인기순 → contentId 순
    private Map<Integer, LinkedPick> linkedPicks(RecommendationType type, List<Favorite> allFavorites,
                                                 Map<Integer, RecommendationCandidate> byContentId,
                                                 Set<Integer> favorited, String language) {
        if (allFavorites.isEmpty() || !(type == RecommendationType.FOOD || type == RecommendationType.MOVIE
                || type == RecommendationType.DRAMA)) {
            return Map.of();
        }
        Map<Integer, LocalDateTime> favoritedAt = allFavorites.stream()
                .collect(Collectors.toMap(Favorite::getContentId, Favorite::getCreatedAt, (a, b) -> a));
        boolean recommendFood = type == RecommendationType.FOOD;
        List<SceneLink> links = recommendFood
                ? foodSceneService.scenesOfVideos(favoritedAt.keySet(), language)
                : foodSceneService.scenesOfFoods(favoritedAt.keySet(), language);

        Map<Integer, List<SceneLink>> byTarget = new HashMap<>();
        for (SceneLink link : links) {
            Integer target = recommendFood ? link.foodContentId() : link.videoContentId();
            if (byContentId.containsKey(target) && !favorited.contains(target)) {
                byTarget.computeIfAbsent(target, k -> new ArrayList<>()).add(link);
            }
        }

        Map<Integer, LinkedPick> picks = new HashMap<>();
        byTarget.forEach((target, targetLinks) -> {
            SceneLink latest = targetLinks.stream()
                    .max(Comparator.comparing((SceneLink l) -> favoritedAt.getOrDefault(linkedId(l, recommendFood), LocalDateTime.MIN))
                            .thenComparing(SceneLink::relationId))
                    .orElseThrow();
            Integer linkedId = linkedId(latest, recommendFood);
            long distinct = targetLinks.stream().map(l -> linkedId(l, recommendFood)).distinct().count();
            picks.put(target, new LinkedPick(byContentId.get(target), (int) distinct, linkedId, latest.scene()));
        });
        return picks;
    }

    // 연결 추천을 앞에 두고, 기존 목록에서 같은 후보는 뺀다. 전체 길이는 MAX_LIST_SIZE 까지
    private static List<RecommendedItem> prependLinked(RecommendationType type, Map<Integer, LinkedPick> linked,
                                                       List<RecommendedItem> items) {
        if (linked.isEmpty()) {
            return items;
        }
        Reason reason = type == RecommendationType.FOOD ? Reason.FROM_VIDEO : Reason.FROM_FOOD;
        Comparator<LinkedPick> order = Comparator.comparingInt(LinkedPick::linkCount).reversed()
                .thenComparing(p -> p.candidate().popularity(), Comparator.reverseOrder())
                .thenComparing(p -> p.candidate().contentId());
        Map<Integer, RecommendedItem> merged = new LinkedHashMap<>();
        linked.values().stream().sorted(order).forEach(p -> merged.put(p.candidate().contentId(),
                new RecommendedItem(p.candidate(), reason, null, LINKED_SCORE)));
        items.forEach(item -> merged.putIfAbsent(item.candidate().contentId(), item));
        return merged.values().stream().limit(MAX_LIST_SIZE).toList();
    }

    // 연결 추천 카드에 근거가 된 찜(요청 언어 이름, 없으면 한국어)과 장면 설명을 붙인다
    private List<PersonalRecommendationResponse> withLinks(List<PersonalRecommendationResponse> responses,
                                                           Map<Integer, LinkedPick> linked, String language) {
        Set<Integer> linkedIds = new HashSet<>();
        responses.stream().map(r -> linked.get(r.contentId())).filter(p -> p != null)
                .forEach(p -> linkedIds.add(p.linkedContentId()));
        if (linkedIds.isEmpty()) {
            return responses;
        }
        Map<Integer, String> titles = new HashMap<>(foodSceneService.titles(linkedIds, "ko"));
        titles.putAll(foodSceneService.titles(linkedIds, language));
        return responses.stream().map(r -> {
            LinkedPick pick = linked.get(r.contentId());
            boolean isLinked = pick != null && (r.reason().equals(Reason.FROM_VIDEO.name()) || r.reason().equals(Reason.FROM_FOOD.name()));
            return isLinked ? r.withLink(pick.linkedContentId(), titles.get(pick.linkedContentId()), pick.scene()) : r;
        }).toList();
    }

    private static Integer linkedId(SceneLink link, boolean recommendFood) {
        return recommendFood ? link.videoContentId() : link.foodContentId();
    }

    private CandidateSource sourceOf(RecommendationType type) {
        return candidateSources.stream()
                .filter(s -> s.supports(type))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("아직 지원하지 않는 추천 타입입니다: " + type));
    }
}
