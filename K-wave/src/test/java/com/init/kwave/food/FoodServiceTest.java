package com.init.kwave.food;

import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.food.dto.FoodCategoryResponse;
import com.init.kwave.food.dto.FoodDetailResponse;
import com.init.kwave.food.dto.FoodListFilter;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.entity.FoodCategory;
import com.init.kwave.food.entity.FoodTranslation;
import com.init.kwave.food.repository.FoodCategoryRepository;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.food.repository.FoodTranslationRepository;
import com.init.kwave.food.repository.RecipeRepository;
import com.init.kwave.food.service.FoodService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
// 공통 음식 준비의 언어별 분류 이름은 테스트마다 하나만 쓰이므로 느슨하게 둔다
@MockitoSettings(strictness = Strictness.LENIENT)
class FoodServiceTest {

    private static final int FOOD_ID = 501;

    @Mock
    private FoodRepository foodRepository;
    @Mock
    private FoodCategoryRepository foodCategoryRepository;
    @Mock
    private FoodTranslationRepository foodTranslationRepository;
    @Mock
    private ContentTranslationRepository contentTranslationRepository;
    @Mock
    private RecipeRepository recipeRepository;
    @Mock
    private TranslatedTitleLoader translatedTitleLoader;

    @InjectMocks
    private FoodService service;

    @Test
    void 요청_언어_글이_있으면_그_언어로_내려준다() {
        givenFood();
        when(contentTranslationRepository.findByContentIdAndLanguage(FOOD_ID, "en"))
                .thenReturn(Optional.of(text("en", "Bibimbap", "Rice bowl")));
        when(foodTranslationRepository.findByContentIdAndLanguage(FOOD_ID, "en"))
                .thenReturn(Optional.of(FoodTranslation.builder().contentId(FOOD_ID).language("en").taste("savory").build()));
        when(recipeRepository.findByFood_ContentIdOrderByRecipeIdAsc(FOOD_ID)).thenReturn(List.of());

        FoodDetailResponse response = service.getFood(FOOD_ID, "en");

        assertThat(response.name()).isEqualTo("Bibimbap");
        assertThat(response.description()).isEqualTo("Rice bowl");
        assertThat(response.taste()).isEqualTo("savory");
        assertThat(response.resolvedLanguage()).isEqualTo("en");
        assertThat(response.nameKo()).isEqualTo("비빔밥");
    }

    @Test
    void 요청_언어_글이_없으면_한국어_글로_대신하고_resolvedLanguage는_ko() {
        givenFood();
        when(contentTranslationRepository.findByContentIdAndLanguage(FOOD_ID, "ja")).thenReturn(Optional.empty());
        when(contentTranslationRepository.findByContentIdAndLanguage(FOOD_ID, "ko"))
                .thenReturn(Optional.of(text("ko", "비빔밥", "밥 위에 나물을 올린 음식")));
        when(foodTranslationRepository.findByContentIdAndLanguage(FOOD_ID, "ko")).thenReturn(Optional.empty());
        when(recipeRepository.findByFood_ContentIdOrderByRecipeIdAsc(FOOD_ID)).thenReturn(List.of());

        FoodDetailResponse response = service.getFood(FOOD_ID, "ja");

        assertThat(response.name()).isEqualTo("비빔밥");
        assertThat(response.description()).isEqualTo("밥 위에 나물을 올린 음식");
        assertThat(response.resolvedLanguage()).isEqualTo("ko");
        assertThat(response.categoryName()).isEqualTo("ご飯・お粥");
    }

    @Test
    void 없는_음식이면_404용_예외() {
        when(foodRepository.findById(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getFood(999, "en")).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void 없는_분류로_목록을_찾으면_거절한다() {
        when(foodCategoryRepository.existsById("PIZZA")).thenReturn(false);

        assertThatThrownBy(() -> service.getFoods(PageRequest.of(0, 20), new FoodListFilter("PIZZA", false, Set.of()), "en"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("PIZZA");
    }

    @Test
    void 분류_목록은_표시_순서대로_음식_수와_함께_내려준다() {
        FoodCategory rice = category("RICE", "Rice & Porridge");
        FoodCategory drink = category("DRINK", "Drinks");
        when(foodCategoryRepository.findAllByOrderBySortOrderAsc()).thenReturn(List.of(rice, drink));
        FoodRepository.CategoryCount count = mock(FoodRepository.CategoryCount.class);
        when(count.getCode()).thenReturn("RICE");
        when(count.getCount()).thenReturn(20L);
        when(foodRepository.countByCategory()).thenReturn(List.of(count));

        List<FoodCategoryResponse> categories = service.getCategories("en");

        assertThat(categories).containsExactly(
                new FoodCategoryResponse("RICE", "Rice & Porridge", 20),
                new FoodCategoryResponse("DRINK", "Drinks", 0));
    }

    private void givenFood() {
        FoodCategory rice = mock(FoodCategory.class);
        when(rice.getCode()).thenReturn("RICE");
        when(rice.nameFor("en")).thenReturn("Rice & Porridge");
        when(rice.nameFor("ja")).thenReturn("ご飯・お粥");
        Food food = Food.builder().externalFoodId("F001").details(new Food.Details("비빔밥", "Bibimbap", rice, 1,
                false, false, true, false, 450, null, null, null, null, null, null, null, null, null, "Q648352", 50)).build();
        org.springframework.test.util.ReflectionTestUtils.setField(food, "contentId", FOOD_ID);
        when(foodRepository.findById(FOOD_ID)).thenReturn(Optional.of(food));
    }

    private static FoodCategory category(String code, String name) {
        FoodCategory category = mock(FoodCategory.class);
        when(category.getCode()).thenReturn(code);
        when(category.nameFor("en")).thenReturn(name);
        return category;
    }

    private static ContentTranslation text(String language, String title, String description) {
        return ContentTranslation.builder().contentId(FOOD_ID).language(language).title(title).description(description).build();
    }
}
