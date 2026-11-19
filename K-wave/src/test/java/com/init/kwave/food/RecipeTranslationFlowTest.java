package com.init.kwave.food;

import com.init.kwave.food.dto.RecipeDetailResponse;
import com.init.kwave.food.dto.RecipeSummaryResponse;
import com.init.kwave.food.dto.RecipeTranslationImportResult;
import com.init.kwave.food.entity.RecipeCookingMethod;
import com.init.kwave.food.entity.RecipeDishType;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.food.repository.RecipeRepository;
import com.init.kwave.food.repository.RecipeStepTranslationRepository;
import com.init.kwave.food.repository.RecipeTranslationRepository;
import com.init.kwave.food.service.RecipeCsvImportService;
import com.init.kwave.food.service.RecipeService;
import com.init.kwave.food.service.RecipeTranslationCsvImportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

// 레시피 CSV → 번역 CSV 적재 → 언어별 조회를 H2 에서 실제 쿼리로 확인한다
@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:recipetr;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RecipeTranslationFlowTest {

    private static final String RECIPE_CSV = "recipe_id,food_id,name,dish_type,cooking_method,ingredients,tip,hash_tag,"
            + "serving_size_g,calories_kcal,carbohydrate_g,protein_g,fat_g,sodium_mg,image_url\n"
            + "28,,새우 두부 계란찜,반찬,찌기,\"연두부 75g(3/4모), 설탕 5g(1작은술)\",시금치로 간을 해요,연두부,,,,,,,\n"
            + "29,,부추 콩가루 찜,반찬,찌기,부추 50g,팁,날콩가루,,,,,,,\n";
    private static final String STEP_CSV = "recipe_id,step_order,description,image_url\n"
            + "28,1,새우를 데친다.,\n28,2,믹서에 간다.,\n28,3,10분 찐다.,\n29,1,부추를 씻는다.,\n";

    @Autowired TestEntityManager em;
    @Autowired RecipeRepository recipeRepository;
    @Autowired FoodRepository foodRepository;
    @Autowired RecipeTranslationRepository translationRepository;
    @Autowired RecipeStepTranslationRepository stepTranslationRepository;
    @TempDir Path dir;

    private RecipeTranslationCsvImportService importer;
    private RecipeService service;

    @BeforeEach
    void setUp() throws IOException {
        RecipeCsvImportService recipes = new RecipeCsvImportService(recipeRepository, foodRepository);
        recipes.importRecipeCsv(csv("recipe.csv", RECIPE_CSV));
        recipes.importStepCsv(csv("step.csv", STEP_CSV));
        flushAndClear();
        importer = new RecipeTranslationCsvImportService(recipeRepository, translationRepository, stepTranslationRepository);
        service = new RecipeService(recipeRepository, translationRepository, stepTranslationRepository);
    }

    @Test
    void 레시피_번역은_식품안전나라_번호로_잇고_다시_적재하면_덮어쓴다() throws IOException {
        RecipeTranslationImportResult first = importer.importRecipeTranslations(csv("tr.csv",
                "recipe_id,language,name,ingredients,tip,hash_tag\n"
                        + "28,EN,Shrimp Tofu Steamed Eggs,\"silken tofu 75g (3/4 block), sugar 5g (1 tsp)\",Season with spinach,Silken tofu\n"
                        + "28,ko,새우,,,\n"
                        + "28,ja,,,,\n"
                        + "999,zh,없음,,,\n"));
        RecipeTranslationImportResult second = importer.importRecipeTranslations(csv("tr2.csv",
                "recipe_id,language,name,ingredients,tip,hash_tag\n28,en,Shrimp Egg Custard,,,\n"));
        flushAndClear();

        assertThat(first).isEqualTo(new RecipeTranslationImportResult(4, 1, 0, 1, 1, 1));
        assertThat(second.updated()).isEqualTo(1);
        assertThat(translationRepository.count()).isEqualTo(1);
    }

    @Test
    void 단계_번역은_원문에_있는_순번만_받는다() throws IOException {
        RecipeTranslationImportResult result = importer.importStepTranslations(csv("st.csv",
                "recipe_id,step_order,language,description\n"
                        + "28,1,en,Blanch the shrimp.\n28,2,en,Blend.\n28,3,en,Steam for 10 minutes.\n"
                        + "28,4,en,No such step.\n29,1,fr,Wash.\n29,1,ja,\n"));

        assertThat(result).isEqualTo(new RecipeTranslationImportResult(6, 3, 0, 1, 1, 1));
    }

    @Test
    void 상세는_요청_언어로_주고_빠진_단계만_한국어로_대신한다() throws IOException {
        importer.importRecipeTranslations(csv("tr.csv", "recipe_id,language,name,ingredients,tip,hash_tag\n"
                + "28,en,Shrimp Tofu Steamed Eggs,\"silken tofu 75g (3/4 block)\",Season with spinach,Silken tofu\n"));
        importer.importStepTranslations(csv("st.csv", "recipe_id,step_order,language,description\n"
                + "28,1,en,Blanch the shrimp.\n28,3,en,Steam for 10 minutes.\n"));
        flushAndClear();
        Integer recipeId = recipeId("28");

        RecipeDetailResponse en = service.getRecipe(recipeId, "en");
        assertThat(en.name()).isEqualTo("Shrimp Tofu Steamed Eggs");
        assertThat(en.resolvedLanguage()).isEqualTo("en");
        assertThat(en.ingredients()).isEqualTo("silken tofu 75g (3/4 block)");
        assertThat(en.dishType()).isEqualTo("SIDE");
        assertThat(en.dishTypeName()).isEqualTo("Side dish");
        assertThat(en.cookingMethodName()).isEqualTo("Steaming");
        assertThat(en.steps()).extracting(RecipeDetailResponse.Step::description)
                .containsExactly("Blanch the shrimp.", "믹서에 간다.", "Steam for 10 minutes.");
        assertThat(en.steps()).extracting(RecipeDetailResponse.Step::resolvedLanguage).containsExactly("en", "ko", "en");

        RecipeDetailResponse ja = service.getRecipe(recipeId, "ja");
        assertThat(ja.name()).isEqualTo("새우 두부 계란찜");
        assertThat(ja.resolvedLanguage()).isEqualTo("ko");
        assertThat(ja.dishTypeName()).isEqualTo("おかず");
        assertThat(ja.steps()).extracting(RecipeDetailResponse.Step::resolvedLanguage).containsOnly("ko");

        RecipeDetailResponse ko = service.getRecipe(recipeId, "ko");
        assertThat(ko.tip()).isEqualTo("시금치로 간을 해요");
        assertThat(ko.dishTypeName()).isEqualTo("반찬");
    }

    @Test
    void 목록은_번역이_있는_레시피만_요청_언어_이름이다() throws IOException {
        importer.importRecipeTranslations(csv("tr.csv", "recipe_id,language,name,ingredients,tip,hash_tag\n"
                + "28,zh,虾仁豆腐蒸蛋,,,\n"));
        flushAndClear();

        var page = service.getRecipes(PageRequest.of(0, 10, Sort.by("recipeId")), null, RecipeDishType.SIDE,
                RecipeCookingMethod.STEAM, "zh");

        assertThat(page.getContent()).extracting(RecipeSummaryResponse::name).containsExactly("虾仁豆腐蒸蛋", "부추 콩가루 찜");
        assertThat(page.getContent()).extracting(RecipeSummaryResponse::resolvedLanguage).containsExactly("zh", "ko");
        assertThat(page.getContent()).extracting(RecipeSummaryResponse::cookingMethodName).containsOnly("蒸");
    }

    private Integer recipeId(String externalId) {
        return recipeRepository.findAllIds().stream().filter(r -> r.getExternalRecipeId().equals(externalId))
                .findFirst().orElseThrow().getRecipeId();
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    private Path csv(String name, String content) throws IOException {
        return Files.writeString(dir.resolve(name), "﻿" + content, StandardCharsets.UTF_8);
    }
}
