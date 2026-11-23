package com.init.kwave.food.service;

import com.init.kwave.food.dto.RecipeTranslationImportResult;
import com.init.kwave.food.entity.RecipeStepTranslation;
import com.init.kwave.food.entity.RecipeTranslation;
import com.init.kwave.food.repository.RecipeRepository;
import com.init.kwave.food.repository.RecipeStepTranslationRepository;
import com.init.kwave.food.repository.RecipeTranslationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.init.kwave.food.service.FoodCsv.integer;
import static com.init.kwave.food.service.FoodCsv.text;

// 레시피·조리 단계 번역 CSV 적재 (scripts/translate_recipes.py 결과). recipe_id 는 식품안전나라 레시피 번호(external_recipe_id).
// 다시 적재하면 새 값으로 덮어쓴다. 한국어는 원문을 쓰므로 en/ja/zh 만 받는다
@Slf4j
@Service
@RequiredArgsConstructor
public class RecipeTranslationCsvImportService {

    private static final Set<String> LANGUAGES = Set.of("en", "ja", "zh");

    private enum Outcome { INSERTED, UPDATED, SKIPPED_LANGUAGE, SKIPPED_EMPTY, SKIPPED_NO_RECIPE }

    private final RecipeRepository recipeRepository;
    private final RecipeTranslationRepository translationRepository;
    private final RecipeStepTranslationRepository stepTranslationRepository;

    /** k_recipe_translation.csv: recipe_id, language, name, ingredients, tip, hash_tag **/
    @Transactional
    public RecipeTranslationImportResult importRecipeTranslations(Path csvPath) {
        Map<String, Integer> recipeIds = recipeIds();
        Map<RecipeTranslation.Key, RecipeTranslation> existing = translationRepository.findAll().stream()
                .collect(Collectors.toMap(t -> new RecipeTranslation.Key(t.getRecipeId(), t.getLanguage()), Function.identity()));
        List<RecipeTranslation> created = new ArrayList<>();
        Map<Outcome, Integer> counts = new EnumMap<>(Outcome.class);
        int total = 0;
        for (Map<String, String> row : FoodCsv.read(csvPath)) {
            total++;
            String language = language(row);
            Integer recipeId = recipeIds.get(text(row, "recipe_id"));
            String name = text(row, "name");
            Outcome outcome;
            if (language == null) {
                outcome = Outcome.SKIPPED_LANGUAGE;
            } else if (name == null) {
                outcome = Outcome.SKIPPED_EMPTY;
            } else if (recipeId == null) {
                outcome = Outcome.SKIPPED_NO_RECIPE;
            } else {
                RecipeTranslation translation = existing.get(new RecipeTranslation.Key(recipeId, language));
                if (translation != null) {
                    translation.update(name, text(row, "ingredients"), text(row, "tip"), text(row, "hash_tag"));
                    outcome = Outcome.UPDATED;
                } else {
                    RecipeTranslation fresh = new RecipeTranslation(recipeId, language, name,
                            text(row, "ingredients"), text(row, "tip"), text(row, "hash_tag"));
                    existing.put(new RecipeTranslation.Key(recipeId, language), fresh);
                    created.add(fresh);
                    outcome = Outcome.INSERTED;
                }
            }
            counts.merge(outcome, 1, Integer::sum);
        }
        translationRepository.saveAll(created);
        RecipeTranslationImportResult result = result(total, counts);
        log.info("레시피 번역 적재 완료: {}", result);
        return result;
    }

    /** k_recipe_step_translation.csv: recipe_id, step_order, language, description. 원문에 없는 단계 순번은 건너뛴다 **/
    @Transactional
    public RecipeTranslationImportResult importStepTranslations(Path csvPath) {
        Map<String, Integer> recipeIds = recipeIds();
        Map<Integer, Set<Integer>> stepOrders = new HashMap<>();
        recipeRepository.findAllStepOrders().forEach(row ->
                stepOrders.computeIfAbsent(row.getRecipeId(), id -> new HashSet<>()).add(row.getStepOrder()));
        Map<RecipeStepTranslation.Key, RecipeStepTranslation> existing = stepTranslationRepository.findAll().stream()
                .collect(Collectors.toMap(t -> new RecipeStepTranslation.Key(t.getRecipeId(), t.getStepOrder(), t.getLanguage()),
                        Function.identity()));
        List<RecipeStepTranslation> created = new ArrayList<>();
        Map<Outcome, Integer> counts = new EnumMap<>(Outcome.class);
        int total = 0;
        for (Map<String, String> row : FoodCsv.read(csvPath)) {
            total++;
            String language = language(row);
            Integer recipeId = recipeIds.get(text(row, "recipe_id"));
            Integer stepOrder = integer(row, "step_order");
            String description = text(row, "description");
            Outcome outcome;
            if (language == null) {
                outcome = Outcome.SKIPPED_LANGUAGE;
            } else if (description == null) {
                outcome = Outcome.SKIPPED_EMPTY;
            } else if (recipeId == null || stepOrder == null
                    || !stepOrders.getOrDefault(recipeId, Set.of()).contains(stepOrder)) {
                outcome = Outcome.SKIPPED_NO_RECIPE;
            } else {
                RecipeStepTranslation.Key key = new RecipeStepTranslation.Key(recipeId, stepOrder, language);
                RecipeStepTranslation translation = existing.get(key);
                if (translation != null) {
                    translation.update(description);
                    outcome = Outcome.UPDATED;
                } else {
                    RecipeStepTranslation fresh = new RecipeStepTranslation(recipeId, stepOrder, language, description);
                    existing.put(key, fresh);
                    created.add(fresh);
                    outcome = Outcome.INSERTED;
                }
            }
            counts.merge(outcome, 1, Integer::sum);
        }
        stepTranslationRepository.saveAll(created);
        RecipeTranslationImportResult result = result(total, counts);
        log.info("조리 단계 번역 적재 완료: {}", result);
        return result;
    }

    private Map<String, Integer> recipeIds() {
        return recipeRepository.findAllIds().stream()
                .collect(Collectors.toMap(RecipeRepository.RecipeIdRow::getExternalRecipeId, RecipeRepository.RecipeIdRow::getRecipeId));
    }

    private static String language(Map<String, String> row) {
        String language = text(row, "language");
        if (language == null) {
            return null;
        }
        language = language.toLowerCase(Locale.ROOT);
        return LANGUAGES.contains(language) ? language : null;
    }

    private static RecipeTranslationImportResult result(int total, Map<Outcome, Integer> counts) {
        return new RecipeTranslationImportResult(total,
                counts.getOrDefault(Outcome.INSERTED, 0),
                counts.getOrDefault(Outcome.UPDATED, 0),
                counts.getOrDefault(Outcome.SKIPPED_LANGUAGE, 0),
                counts.getOrDefault(Outcome.SKIPPED_EMPTY, 0),
                counts.getOrDefault(Outcome.SKIPPED_NO_RECIPE, 0));
    }
}
