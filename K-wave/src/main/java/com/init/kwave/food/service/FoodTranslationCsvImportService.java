package com.init.kwave.food.service;

import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.food.dto.FoodTranslationImportResult;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.entity.FoodTranslation;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.food.repository.FoodTranslationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.init.kwave.food.service.FoodCsv.text;

@Slf4j
@Service
@RequiredArgsConstructor
public class FoodTranslationCsvImportService {

    // 음식은 한국어 소개 원문이 따로 없어서 ko 도 이 CSV 로 들어온다
    private static final Set<String> LANGUAGES = Set.of("ko", "en", "zh", "ja");

    private enum Outcome { INSERTED, UPDATED, SKIPPED_LANGUAGE, SKIPPED_EMPTY, SKIPPED_NO_FOOD }

    private final FoodRepository foodRepository;
    private final ContentTranslationRepository contentTranslationRepository;
    private final FoodTranslationRepository foodTranslationRepository;

    // k_food_translation.csv(food_id, language, name, description, ingredients, taste, how_to_eat)를 적재한다.
    // 이름·소개는 content_translation, 주재료·맛·먹는 법은 food_translation 에 넣거나 새 값으로 바꾼다
    @Transactional
    public FoodTranslationImportResult importTranslationCsv(Path csvPath) {
        Map<String, Integer> contentIds = foodRepository.findAll().stream()
                .collect(Collectors.toMap(Food::getExternalFoodId, Food::getContentId));
        Map<Outcome, Integer> counts = new EnumMap<>(Outcome.class);
        int total = 0;
        for (Map<String, String> row : FoodCsv.read(csvPath)) {
            total++;
            counts.merge(importRow(row, contentIds), 1, Integer::sum);
        }

        FoodTranslationImportResult result = new FoodTranslationImportResult(
                total,
                counts.getOrDefault(Outcome.INSERTED, 0),
                counts.getOrDefault(Outcome.UPDATED, 0),
                counts.getOrDefault(Outcome.SKIPPED_LANGUAGE, 0),
                counts.getOrDefault(Outcome.SKIPPED_EMPTY, 0),
                counts.getOrDefault(Outcome.SKIPPED_NO_FOOD, 0));
        log.info("음식 소개 글 적재 완료: {}", result);
        return result;
    }

    private Outcome importRow(Map<String, String> row, Map<String, Integer> contentIds) {
        String language = text(row, "language");
        if (language == null || !LANGUAGES.contains(language)) {
            return Outcome.SKIPPED_LANGUAGE;
        }
        String name = text(row, "name");
        if (name == null) {
            return Outcome.SKIPPED_EMPTY;
        }
        Integer contentId = contentIds.get(text(row, "food_id"));
        if (contentId == null) {
            return Outcome.SKIPPED_NO_FOOD;
        }
        boolean existed = saveNameAndDescription(contentId, language, name, text(row, "description"));
        saveDetails(contentId, language, text(row, "ingredients"), text(row, "taste"), text(row, "how_to_eat"));
        return existed ? Outcome.UPDATED : Outcome.INSERTED;
    }

    // 같은 언어 이름·소개가 있으면 바꾸고 true, 없으면 새로 넣고 false
    private boolean saveNameAndDescription(Integer contentId, String language, String name, String description) {
        ContentTranslation existing = contentTranslationRepository.findByContentIdAndLanguage(contentId, language).orElse(null);
        if (existing != null) {
            existing.changeText(name, description);
            return true;
        }
        contentTranslationRepository.save(ContentTranslation.builder()
                .contentId(contentId).language(language).title(name).description(description).build());
        return false;
    }

    private void saveDetails(Integer contentId, String language, String ingredients, String taste, String howToEat) {
        foodTranslationRepository.findByContentIdAndLanguage(contentId, language).ifPresentOrElse(
                existing -> existing.changeText(ingredients, taste, howToEat),
                () -> foodTranslationRepository.save(FoodTranslation.builder()
                        .contentId(contentId).language(language)
                        .ingredients(ingredients).taste(taste).howToEat(howToEat).build()));
    }
}
