package com.init.kwave.food.service;

import com.init.kwave.foodscene.service.FoodSceneService;

import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.food.dto.FoodCategoryResponse;
import com.init.kwave.food.dto.FoodDetailResponse;
import com.init.kwave.food.dto.FoodListFilter;
import com.init.kwave.food.dto.FoodResponse;
import com.init.kwave.food.dto.RecipeSummaryResponse;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.entity.FoodTranslation;
import com.init.kwave.food.repository.FoodCategoryRepository;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.food.repository.FoodSpecifications;
import com.init.kwave.food.repository.FoodTranslationRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FoodService {

    // 빼고 싶은 재료 코드 → Food 의 boolean 필드
    private static final Map<String, String> EXCLUDE_FIELDS = Map.of(
            "PORK", "containsPork",
            "BEEF", "containsBeef",
            "SEAFOOD", "containsSeafood");

    private final FoodRepository foodRepository;
    private final FoodCategoryRepository foodCategoryRepository;
    private final FoodTranslationRepository foodTranslationRepository;
    private final ContentTranslationRepository contentTranslationRepository;
    private final RecipeService recipeService;
    private final TranslatedTitleLoader translatedTitleLoader;
    private final FoodSceneService foodSceneService;

    /** 음식 목록 (분류·채식·재료 제외·맵기 조건, 이름은 요청 언어, 번역이 없으면 한국어) **/
    public Page<FoodResponse> getFoods(Pageable pageable, FoodListFilter filter, String language) {
        Specification<Food> spec = FoodSpecifications.all();
        if (filter.categoryCode() != null) {
            if (!foodCategoryRepository.existsById(filter.categoryCode())) {
                throw new IllegalArgumentException("없는 음식 분류입니다: " + filter.categoryCode());
            }
            spec = spec.and(FoodSpecifications.inCategory(filter.categoryCode()));
        }
        if (filter.vegetarianOnly()) {
            spec = spec.and(FoodSpecifications.vegetarian());
        }
        for (String excluded : filter.excluded()) {
            spec = spec.and(FoodSpecifications.without(EXCLUDE_FIELDS.get(excluded)));
        }
        if (filter.minSpice() != null || filter.maxSpice() != null) {
            spec = spec.and(FoodSpecifications.spiceBetween(filter.minSpice(), filter.maxSpice()));
        }
        Page<Food> foods = foodRepository.findAll(spec, pageable);
        Map<Integer, String> names = translatedTitleLoader.titles(
                foods.getContent().stream().map(Food::getContentId).toList(), language);
        return foods.map(food -> FoodResponse.from(food, names.get(food.getContentId()), language));
    }

    /** 음식 상세 (소개 글은 요청 언어, 없으면 한국어) + 연결된 레시피 **/
    public FoodDetailResponse getFood(Integer foodId, String language) {
        Food food = foodRepository.findById(foodId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 음식입니다: " + foodId));

        ContentTranslation text = contentTranslationRepository.findByContentIdAndLanguage(foodId, language).orElse(null);
        String resolvedLanguage = language;
        if (text == null && !SupportedLanguage.KOREAN.equals(language)) {
            resolvedLanguage = SupportedLanguage.KOREAN;
            text = contentTranslationRepository.findByContentIdAndLanguage(foodId, resolvedLanguage).orElse(null);
        }
        FoodTranslation details = foodTranslationRepository.findByContentIdAndLanguage(foodId, resolvedLanguage).orElse(null);
        // 레시피 이름·요리 종류도 요청 언어 (레시피 번역이 없으면 한국어)
        List<RecipeSummaryResponse> recipes = recipeService.getRecipesOfFood(foodId, language);
        return FoodDetailResponse.from(food, text, details, resolvedLanguage, language, recipes,
                foodSceneService.videosOfFood(foodId, language));
    }

    /** 음식 분류 목록 (표시 순서대로, 분류 이름은 요청 언어) **/
    public List<FoodCategoryResponse> getCategories(String language) {
        Map<String, Long> counts = foodRepository.countByCategory().stream()
                .collect(Collectors.toMap(FoodRepository.CategoryCount::getCode, FoodRepository.CategoryCount::getCount));
        return foodCategoryRepository.findAllByOrderBySortOrderAsc().stream()
                .map(c -> new FoodCategoryResponse(c.getCode(), c.nameFor(language), counts.getOrDefault(c.getCode(), 0L)))
                .toList();
    }
}
