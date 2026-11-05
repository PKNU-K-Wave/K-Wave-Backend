package com.init.kwave.food.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.food.dto.FoodCategoryResponse;
import com.init.kwave.food.dto.FoodDetailResponse;
import com.init.kwave.food.dto.FoodListFilter;
import com.init.kwave.food.dto.FoodResponse;
import com.init.kwave.food.service.FoodService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@Tag(name = "음식", description = "대표 한식")
@RequestMapping("/api/v1/foods")
@RequiredArgsConstructor
public class FoodController {

    private static final int MAX_PAGE_SIZE = 50;
    private static final long MAX_OFFSET = 10_000;
    private static final String DEFAULT_SORT = "popularity";
    // lang 을 안 보내면 영상 API 와 같이 영어로 응답한다
    private static final String DEFAULT_LANGUAGE = "en";
    // 대소문자를 무시하고 받은 정렬 이름을 실제 필드 이름으로 바꾼다. 이름순은 한국어 이름 기준
    private static final Map<String, String> SORTS = Map.of(
            "popularity", "wikipediaLanguages",
            "name", "name");
    private static final Set<String> EXCLUDES = Set.of("PORK", "BEEF", "SEAFOOD");

    private final FoodService foodService;

    @GetMapping
    public ResponseEntity<ApiResponse<Page<FoodResponse>>> getFoods(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String direction,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "false") boolean vegetarian,
            @RequestParam(required = false) String exclude,
            @RequestParam(required = false) String lang
    ) {
        int pageSize = clampSize(size);
        validatePage(page, pageSize);
        Pageable pageable = PageRequest.of(page, pageSize, sort(sort, direction));
        FoodListFilter filter = new FoodListFilter(categoryCode(category), vegetarian, excludes(exclude));
        return ResponseEntity.ok(ApiResponse.ok(
                foodService.getFoods(pageable, filter, SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
    }

    @GetMapping("/categories")
    public ResponseEntity<ApiResponse<List<FoodCategoryResponse>>> getCategories(
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(foodService.getCategories(SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
    }

    @GetMapping("/{foodId}")
    public ResponseEntity<ApiResponse<FoodDetailResponse>> getFood(
            @PathVariable Integer foodId,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(foodService.getFood(foodId, SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
    }

    // page 가 음수이거나 page × size 가 상한을 넘으면 400 으로 거절한다
    private void validatePage(int page, int pageSize) {
        if (page < 0) {
            throw new IllegalArgumentException("page 는 0 이상이어야 합니다");
        }
        if ((long) page * pageSize > MAX_OFFSET) {
            throw new IllegalArgumentException("page × size 는 " + MAX_OFFSET + " 이하여야 합니다");
        }
    }

    // size 가 1 미만이면 400, 50 을 넘으면 50 으로 맞춘다
    private int clampSize(int size) {
        if (size < 1) {
            throw new IllegalArgumentException("size 는 1 이상이어야 합니다");
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    // sort·direction 으로 정렬을 만든다. 방향을 안 보내면 인기순은 내림차순, 이름순은 오름차순. 같은 값끼리는 foodId 로 고정한다
    private static Sort sort(String sort, String direction) {
        String key = sort == null || sort.isBlank() ? DEFAULT_SORT : sort.trim().toLowerCase(Locale.ROOT);
        String property = SORTS.get(key);
        if (property == null) {
            throw new IllegalArgumentException("sort 는 popularity, name 중 하나여야 합니다: " + sort);
        }
        Sort.Direction defaultDirection = "name".equals(key) ? Sort.Direction.ASC : Sort.Direction.DESC;
        return Sort.by(direction(direction, defaultDirection), property).and(Sort.by("contentId"));
    }

    private static Sort.Direction direction(String direction, Sort.Direction defaultDirection) {
        if (direction == null || direction.isBlank()) {
            return defaultDirection;
        }
        return switch (direction.trim().toLowerCase(Locale.ROOT)) {
            case "asc" -> Sort.Direction.ASC;
            case "desc" -> Sort.Direction.DESC;
            default -> throw new IllegalArgumentException("direction 은 asc 또는 desc 여야 합니다: " + direction);
        };
    }

    // 분류 코드는 대소문자를 무시한다. 없는 코드인지는 서비스가 확인한다
    private static String categoryCode(String category) {
        return category == null || category.isBlank() ? null : category.trim().toUpperCase(Locale.ROOT);
    }

    // exclude=PORK,SEAFOOD 처럼 쉼표로 여러 개. 모르는 값이면 400
    private static Set<String> excludes(String exclude) {
        if (exclude == null || exclude.isBlank()) {
            return Set.of();
        }
        Set<String> values = Arrays.stream(exclude.split(","))
                .map(v -> v.trim().toUpperCase(Locale.ROOT))
                .filter(v -> !v.isEmpty())
                .collect(Collectors.toSet());
        for (String value : values) {
            if (!EXCLUDES.contains(value)) {
                throw new IllegalArgumentException("exclude 는 PORK, BEEF, SEAFOOD 중에서 쉼표로 골라야 합니다: " + exclude);
            }
        }
        return values;
    }
}
