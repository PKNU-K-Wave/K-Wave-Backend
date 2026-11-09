package com.init.kwave.food;

import com.init.kwave.food.dto.RecipeImportResult;
import com.init.kwave.food.dto.RecipeStepImportResult;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.entity.Recipe;
import com.init.kwave.food.entity.RecipeStep;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.food.repository.RecipeRepository;
import com.init.kwave.food.service.RecipeCsvImportService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecipeCsvImportServiceTest {

    private static final String RECIPE_HEADER = "recipe_id,food_id,name,dish_type,cooking_method,ingredients,tip,hash_tag,"
            + "serving_size_g,calories_kcal,carbohydrate_g,protein_g,fat_g,sodium_mg,image_url\n";
    private static final String STEP_HEADER = "recipe_id,step_order,description,image_url\n";

    @Mock
    private RecipeRepository recipeRepository;
    @Mock
    private FoodRepository foodRepository;

    @InjectMocks
    private RecipeCsvImportService service;

    @TempDir
    Path tempDir;

    @Test
    void food_id_가_있으면_대표_음식에_연결하고_없거나_모르면_연결하지_않는다() throws IOException {
        Food kimchiJjigae = mock(Food.class);
        when(kimchiJjigae.getExternalFoodId()).thenReturn("F065");
        when(foodRepository.findAll()).thenReturn(List.of(kimchiJjigae));
        when(recipeRepository.findAll()).thenReturn(List.of());
        when(recipeRepository.save(any(Recipe.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RecipeImportResult result = service.importRecipeCsv(writeCsv("k_recipe.csv", RECIPE_HEADER + """
                101,F065,닭고기김치찌개,국&찌개,끓이기,"김치 100g
                닭고기 50g",,김치,,220,10,15,5,900,https://img/1.png
                102,,토마토샐러드,반찬,기타,,,,,80,,,,,
                103,F999,없는음식레시피,반찬,기타,,,,,,,,,,
                """));

        ArgumentCaptor<Recipe> captor = ArgumentCaptor.forClass(Recipe.class);
        verify(recipeRepository, times(3)).save(captor.capture());
        List<Recipe> saved = captor.getAllValues();
        assertThat(saved.get(0).getFood()).isSameAs(kimchiJjigae);
        assertThat(saved.get(0).getIngredients()).isEqualTo("김치 100g\n닭고기 50g");
        assertThat(saved.get(1).getFood()).isNull();
        assertThat(saved.get(2).getFood()).isNull();
        assertThat(result).isEqualTo(new RecipeImportResult(3, 3, 0, 1, 0));
    }

    @Test
    void 조리_단계는_레시피별로_모아_넣고_없는_레시피의_단계는_건너뛴다() throws IOException {
        Recipe recipe = recipe("101");
        when(recipeRepository.findAll()).thenReturn(List.of(recipe));

        RecipeStepImportResult result = service.importStepCsv(writeCsv("k_recipe_step.csv", STEP_HEADER + """
                101,1,김치를 썬다,https://img/s1.png
                101,2,끓인다,
                999,1,없는 레시피,
                """));

        assertThat(recipe.getSteps()).extracting(RecipeStep::getStepOrder, RecipeStep::getDescription)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(1, "김치를 썬다"),
                        org.assertj.core.groups.Tuple.tuple(2, "끓인다"));
        assertThat(result).isEqualTo(new RecipeStepImportResult(3, 1, 2, 1));
        verify(recipeRepository, never()).save(any());
    }

    @Test
    void 조리_단계를_다시_넣으면_같은_순서는_내용만_바꾸고_없어진_순서는_지운다() {
        Recipe recipe = recipe("101");
        recipe.replaceSteps(List.of(step(1, "옛 1단계"), step(2, "옛 2단계"), step(3, "옛 3단계")));
        RecipeStep first = recipe.getSteps().get(0);

        recipe.replaceSteps(List.of(step(1, "새 1단계"), step(2, "새 2단계")));

        assertThat(recipe.getSteps()).extracting(RecipeStep::getStepOrder, RecipeStep::getDescription)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(1, "새 1단계"),
                        org.assertj.core.groups.Tuple.tuple(2, "새 2단계"));
        assertThat(recipe.getSteps().get(0)).isSameAs(first);
    }

    private static RecipeStep.Content step(int order, String description) {
        return new RecipeStep.Content(order, description, null);
    }

    private static Recipe recipe(String externalId) {
        return Recipe.builder().externalRecipeId(externalId).details(new Recipe.Details(
                null, "레시피", null, null, null, null, null, null, null, null, null, null, null, null)).build();
    }

    private Path writeCsv(String name, String content) throws IOException {
        Path path = tempDir.resolve(name);
        Files.writeString(path, "﻿" + content, StandardCharsets.UTF_8);
        return path;
    }
}
