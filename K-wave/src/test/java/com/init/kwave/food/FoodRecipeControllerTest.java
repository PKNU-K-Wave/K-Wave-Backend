package com.init.kwave.food;

import com.init.kwave.food.controller.FoodController;
import com.init.kwave.food.controller.RecipeController;
import com.init.kwave.food.dto.FoodListFilter;
import com.init.kwave.food.entity.RecipeCookingMethod;
import com.init.kwave.food.entity.RecipeDishType;
import com.init.kwave.food.service.FoodService;
import com.init.kwave.food.service.RecipeService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class FoodRecipeControllerTest {

    private final FoodService foodService = mock(FoodService.class);
    private final FoodController foodController = new FoodController(foodService);
    private final RecipeService recipeService = mock(RecipeService.class);
    private final RecipeController recipeController = new RecipeController(recipeService);

    @Test
    void 음식_목록_기본_정렬은_인기순_내림차순이고_같은_값은_foodId_로_고정한다() {
        foodController.getFoods(0, 20, null, null, null, false, null, null);

        assertThat(captureFoodPageable().getSort())
                .containsExactly(Sort.Order.desc("wikipediaLanguages"), Sort.Order.asc("contentId"));
    }

    @Test
    void 이름순은_방향을_안_보내면_오름차순() {
        foodController.getFoods(0, 20, "NAME", null, null, false, null, null);

        assertThat(captureFoodPageable().getSort())
                .containsExactly(Sort.Order.asc("name"), Sort.Order.asc("contentId"));
    }

    @Test
    void 분류는_대문자로_바꾸고_제외_재료는_쉼표로_여러_개_받는다() {
        foodController.getFoods(0, 20, null, null, "stew", true, " pork, Seafood ", "ja");

        ArgumentCaptor<FoodListFilter> captor = ArgumentCaptor.forClass(FoodListFilter.class);
        verify(foodService).getFoods(any(Pageable.class), captor.capture(), eq("ja"));
        assertThat(captor.getValue()).isEqualTo(new FoodListFilter("STEW", true, Set.of("PORK", "SEAFOOD")));
    }

    @Test
    void 모르는_정렬_제외_재료는_거절한다() {
        assertThatThrownBy(() -> foodController.getFoods(0, 20, "calories", null, null, false, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("popularity");
        assertThatThrownBy(() -> foodController.getFoods(0, 20, null, null, null, false, "CHICKEN", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exclude");
    }

    @Test
    void 레시피_목록은_요리_종류_조리_방법_코드를_대소문자_무시하고_받는다() {
        recipeController.getRecipes(0, 20, 501, "soup", "Boil", null);

        verify(recipeService).getRecipes(any(Pageable.class), eq(501), eq(RecipeDishType.SOUP), eq(RecipeCookingMethod.BOIL), eq("en"));
    }

    @Test
    void 레시피_조건을_안_보내면_전체() {
        recipeController.getRecipes(0, 20, null, " ", null, "JA");

        verify(recipeService).getRecipes(any(Pageable.class), isNull(), isNull(), isNull(), eq("ja"));
    }

    @Test
    void 모르는_요리_종류_코드는_거절한다() {
        assertThatThrownBy(() -> recipeController.getRecipes(0, 20, null, "반찬", null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("dishType");
    }

    @Test
    void 원본_요리_종류_값을_코드로_바꾼다() {
        assertThat(RecipeDishType.fromLabel("국&찌개")).contains(RecipeDishType.SOUP);
        assertThat(RecipeCookingMethod.fromLabel("튀기기")).contains(RecipeCookingMethod.FRY);
        assertThat(RecipeDishType.fromLabel("모름")).isEmpty();
    }

    private Pageable captureFoodPageable() {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(foodService).getFoods(captor.capture(), any(FoodListFilter.class), any());
        return captor.getValue();
    }
}
