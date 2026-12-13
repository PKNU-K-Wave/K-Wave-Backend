package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.init.kwave.chat.agent.ChatTool;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.food.dto.FoodDetailResponse;
import com.init.kwave.food.dto.RecipeDetailResponse;
import com.init.kwave.food.dto.RecipeSummaryResponse;
import com.init.kwave.food.service.FoodService;
import com.init.kwave.food.service.RecipeService;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.init.kwave.chat.agent.tool.AgentCards.*;
import static com.init.kwave.chat.agent.tool.ToolArgs.*;

/** 음식 정보와 레시피: 맛·맵기·채식 여부, 레시피 목록, 첫 레시피의 재료와 조리 단계 */
@Order(8)
@Component
@RequiredArgsConstructor
class RecipesTool implements ChatTool {

    static final int MAX_STEPS = 8;
    private final FoodService foodService;
    private final RecipeService recipeService;

    @Override
    public String name() {
        return "get_recipes";
    }

    @Override
    public String description() {
        return "A Korean food by foodId: description, taste, spice level, vegetarian or not, and its recipes "
                + "with ingredients and cooking steps for the first recipe.";
    }

    @Override
    public Map<String, Object> parameters() {
        return object(Map.of("foodId", integer("foodId from search_catalog or get_food_scenes")), "foodId");
    }

    @Override
    public ToolResult execute(JsonNode args, String language) {
        Integer foodId = requiredInt(args, "foodId");
        FoodDetailResponse f = foodService.getFood(foodId, language);
        List<RecipeSummaryResponse> recipes = first(recipeService.getRecipesOfFood(foodId, language), 3);
        RecipeDetailResponse detail = recipes.isEmpty() ? null : recipeService.getRecipe(recipes.get(0).recipeId(), language);
        Map<String, Object> summary = row(
                "foodId", f.foodId(), "name", f.name(), "nameKo", f.nameKo(), "category", f.categoryName(),
                "about", clip(f.description(), 250), "taste", clip(f.taste(), 120), "spiceLevel", f.spiceLevel(),
                "vegetarian", f.isVegetarian(),
                // 레시피가 없으면 0 으로 분명히 알려서 모델이 만들어 내지 않게 한다
                "recipeCount", recipes.size(),
                "recipes", recipes.stream().map(r -> row("recipeId", r.recipeId(), "name", r.name())).toList(),
                "firstRecipe", detail == null ? null : row(
                        "ingredients", clip(detail.ingredients(), 300),
                        "steps", first(detail.steps(), MAX_STEPS).stream().map(step -> clip(step.description(), 120)).toList()));
        List<RecommendationResponse> cards = new ArrayList<>();
        recipes.forEach(r -> cards.add(recipe(r)));
        cards.add(food(f.foodId(), f.foodId(), f.name(), f.categoryName(), f.imageUrl(), f.description()));
        // 레시피가 있으면 첫 레시피가 주인공 카드, 없으면 음식 카드만 (고정하지 않음)
        return recipes.isEmpty() ? ToolResult.of(summary, cards) : ToolResult.detail(summary, cards);
    }
}
