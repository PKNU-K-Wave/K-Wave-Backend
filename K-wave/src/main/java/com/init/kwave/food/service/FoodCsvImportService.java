package com.init.kwave.food.service;

import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.SubcategoryRepository;
import com.init.kwave.food.dto.FoodImportResult;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.entity.FoodCategory;
import com.init.kwave.food.repository.FoodCategoryRepository;
import com.init.kwave.food.repository.FoodRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.init.kwave.food.service.FoodCsv.decimal;
import static com.init.kwave.food.service.FoodCsv.integer;
import static com.init.kwave.food.service.FoodCsv.text;
import static com.init.kwave.food.service.FoodCsv.yes;

@Slf4j
@Service
@RequiredArgsConstructor
public class FoodCsvImportService {

    private final FoodRepository foodRepository;
    private final FoodCategoryRepository foodCategoryRepository;
    private final ContentRepository contentRepository;
    private final SubcategoryRepository subcategoryRepository;

    // k_food.csv 를 적재한다. 처음 보는 food_id 는 content(FOOD)와 함께 만들고, 이미 있으면 CSV 값으로 덮어쓴다.
    // food_id 나 이름이 비었거나 모르는 분류 코드인 행은 건너뛴다
    @Transactional
    public FoodImportResult importFoodCsv(Path csvPath) {
        Subcategory subcategory = subcategoryRepository.findByCode("FOOD")
                .orElseThrow(() -> new EntityNotFoundException("FOOD subcategory not found"));
        Map<String, FoodCategory> categories = foodCategoryRepository.findAll().stream()
                .collect(Collectors.toMap(FoodCategory::getCode, Function.identity()));

        int total = 0;
        int inserted = 0;
        int updated = 0;
        int skipped = 0;
        for (Map<String, String> row : FoodCsv.read(csvPath)) {
            total++;
            String externalFoodId = text(row, "food_id");
            FoodCategory category = categories.get(text(row, "category_code"));
            if (externalFoodId == null || text(row, "name") == null || category == null) {
                skipped++;
                continue;
            }
            Food.Details details = details(row, category);
            Food existing = foodRepository.findByExternalFoodId(externalFoodId).orElse(null);
            if (existing != null) {
                existing.update(details);
                updated++;
                continue;
            }
            Content content = contentRepository.save(Content.builder().subcategory(subcategory).build());
            foodRepository.save(Food.builder().content(content).externalFoodId(externalFoodId).details(details).build());
            inserted++;
        }

        FoodImportResult result = new FoodImportResult(total, inserted, updated, skipped);
        log.info("음식 적재 완료: {}", result);
        return result;
    }

    private static Food.Details details(Map<String, String> row, FoodCategory category) {
        Integer wikipediaLanguages = integer(row, "wikipedia_languages");
        return new Food.Details(
                text(row, "name"),
                text(row, "name_romanized"),
                category,
                integer(row, "spice_level"),
                yes(row, "is_vegetarian"),
                yes(row, "contains_pork"),
                yes(row, "contains_beef"),
                yes(row, "contains_seafood"),
                integer(row, "serving_size_g"),
                decimal(row, "calories_kcal"),
                decimal(row, "carbohydrate_g"),
                decimal(row, "protein_g"),
                decimal(row, "fat_g"),
                decimal(row, "sodium_mg"),
                text(row, "image_url"),
                text(row, "image_author"),
                text(row, "image_license"),
                text(row, "image_source_url"),
                text(row, "wikidata_id"),
                wikipediaLanguages == null ? 0 : wikipediaLanguages);
    }
}
