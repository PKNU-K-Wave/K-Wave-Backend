package com.init.kwave.recommendation.personal;

import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.recommendation.dto.PersonalRecommendationResponse;
import com.init.kwave.recommendation.personal.RecommendationComposer.RecommendedItem;
import com.init.kwave.recommendation.personal.RecommendationWeights.DomainWeights;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

// 음식 후보 (#127). 장르 자리에 음식 분류(category_code)를 쓰고, 인기는 위키백과 언어판 수(외국에 알려진 정도)를 쓴다.
// 출시일이 없어 최신성은 0
@Component
@RequiredArgsConstructor
public class FoodCandidateSource implements CandidateSource {

    private final FoodRepository foodRepository;
    private final TranslatedTitleLoader translatedTitleLoader;

    @Override
    public boolean supports(RecommendationType type) {
        return type == RecommendationType.FOOD;
    }

    @Override
    public List<RecommendationCandidate> loadCandidates(RecommendationType type) {
        List<Food> foods = foodRepository.findAllByOrderByContentIdAsc();
        int maxLanguages = foods.stream().mapToInt(FoodCandidateSource::languages).max().orElse(0);
        return foods.stream().map(f -> {
            double popularity = maxLanguages == 0 ? 0 : (double) languages(f) / maxLanguages;
            return new RecommendationCandidate(
                    f.getContentId(),
                    RecommendationCandidate.evenGenres(List.of(f.getCategory().getCode())),
                    popularity,
                    0,
                    popularity,
                    null);
        }).toList();
    }

    @Override
    public DomainWeights weights() {
        return RecommendationWeights.FOOD;
    }

    @Override
    public List<PersonalRecommendationResponse> toResponses(
            List<RecommendedItem> items, RecommendationType type, String language) {
        List<Integer> contentIds = items.stream().map(i -> i.candidate().contentId()).toList();
        Map<Integer, Food> foods = foodRepository.findAllById(contentIds).stream()
                .collect(Collectors.toMap(Food::getContentId, Function.identity()));
        // 한국어 요청이면 비어 있어 원문(한국어 이름)을 쓴다
        Map<Integer, String> names = translatedTitleLoader.titles(contentIds, language);
        return items.stream().map(item -> {
            Food food = foods.get(item.candidate().contentId());
            return PersonalRecommendationResponse.of(item, type,
                    names.getOrDefault(food.getContentId(), food.getName()), null, food.getImageUrl(),
                    List.copyOf(item.candidate().genres().keySet()));
        }).toList();
    }

    private static int languages(Food food) {
        return food.getWikipediaLanguages() == null ? 0 : food.getWikipediaLanguages();
    }
}
