package com.init.kwave.food.service;

import com.init.kwave.food.dto.RecipeImportResult;
import com.init.kwave.food.dto.RecipeStepImportResult;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.entity.Recipe;
import com.init.kwave.food.entity.RecipeStep;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.food.repository.RecipeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.init.kwave.food.service.FoodCsv.decimal;
import static com.init.kwave.food.service.FoodCsv.integer;
import static com.init.kwave.food.service.FoodCsv.text;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecipeCsvImportService {

    private final RecipeRepository recipeRepository;
    private final FoodRepository foodRepository;

    // k_recipe.csv 를 적재한다. 처음 보는 recipe_id 는 새로 넣고, 이미 있으면 CSV 값으로 덮어쓴다.
    // food_id 가 있으면 그 대표 음식에 연결한다 (음식 CSV 를 먼저 적재해야 한다)
    @Transactional
    public RecipeImportResult importRecipeCsv(Path csvPath) {
        Map<String, Food> foods = foodRepository.findAll().stream()
                .collect(Collectors.toMap(Food::getExternalFoodId, Function.identity()));
        Map<String, Recipe> recipes = recipesByExternalId();

        int total = 0;
        int inserted = 0;
        int updated = 0;
        int linked = 0;
        int skipped = 0;
        for (Map<String, String> row : FoodCsv.read(csvPath)) {
            total++;
            String externalRecipeId = text(row, "recipe_id");
            if (externalRecipeId == null || text(row, "name") == null) {
                skipped++;
                continue;
            }
            String foodId = text(row, "food_id");
            Recipe.Details details = details(row, foodId == null ? null : foods.get(foodId));
            if (details.food() != null) {
                linked++;
            }
            Recipe existing = recipes.get(externalRecipeId);
            if (existing != null) {
                existing.update(details);
                updated++;
                continue;
            }
            recipes.put(externalRecipeId, recipeRepository.save(
                    Recipe.builder().externalRecipeId(externalRecipeId).details(details).build()));
            inserted++;
        }

        RecipeImportResult result = new RecipeImportResult(total, inserted, updated, linked, skipped);
        log.info("레시피 적재 완료: {}", result);
        return result;
    }

    // k_recipe_step.csv 를 적재한다. 레시피마다 단계를 CSV 내용과 같게 맞춘다 (레시피 CSV 를 먼저 적재해야 한다)
    @Transactional
    public RecipeStepImportResult importStepCsv(Path csvPath) {
        Map<String, Recipe> recipes = recipesByExternalId();
        Map<String, List<RecipeStep.Content>> stepsByRecipe = new LinkedHashMap<>();
        int total = 0;
        int skipped = 0;
        for (Map<String, String> row : FoodCsv.read(csvPath)) {
            total++;
            String externalRecipeId = text(row, "recipe_id");
            Integer stepOrder = integer(row, "step_order");
            String description = text(row, "description");
            if (externalRecipeId == null || stepOrder == null || description == null
                    || !recipes.containsKey(externalRecipeId)) {
                skipped++;
                continue;
            }
            stepsByRecipe.computeIfAbsent(externalRecipeId, k -> new ArrayList<>())
                    .add(new RecipeStep.Content(stepOrder, description, text(row, "image_url")));
        }
        stepsByRecipe.forEach((id, steps) -> recipes.get(id).replaceSteps(steps));

        int saved = stepsByRecipe.values().stream().mapToInt(List::size).sum();
        RecipeStepImportResult result = new RecipeStepImportResult(total, stepsByRecipe.size(), saved, skipped);
        log.info("레시피 조리 단계 적재 완료: {}", result);
        return result;
    }

    private Map<String, Recipe> recipesByExternalId() {
        return recipeRepository.findAll().stream()
                .collect(Collectors.toMap(Recipe::getExternalRecipeId, Function.identity()));
    }

    private static Recipe.Details details(Map<String, String> row, Food food) {
        return new Recipe.Details(
                food,
                text(row, "name"),
                text(row, "dish_type"),
                text(row, "cooking_method"),
                text(row, "ingredients"),
                text(row, "tip"),
                text(row, "hash_tag"),
                decimal(row, "serving_size_g"),
                decimal(row, "calories_kcal"),
                decimal(row, "carbohydrate_g"),
                decimal(row, "protein_g"),
                decimal(row, "fat_g"),
                decimal(row, "sodium_mg"),
                text(row, "image_url"));
    }
}
