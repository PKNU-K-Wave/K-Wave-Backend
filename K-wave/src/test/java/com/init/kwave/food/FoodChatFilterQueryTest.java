package com.init.kwave.food;

import com.init.kwave.content.entity.Category;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.food.dto.FoodListFilter;
import com.init.kwave.food.dto.FoodResponse;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.entity.FoodCategory;
import com.init.kwave.food.repository.FoodCategoryRepository;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.food.repository.FoodTranslationRepository;
import com.init.kwave.food.service.FoodService;
import com.init.kwave.food.service.RecipeService;
import com.init.kwave.foodscene.service.FoodSceneService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

// 챗봇 음식 추천 조건(맵기 범위·분류·빼는 재료)과 인기순을 H2 에서 실제 쿼리로 확인한다 (#166)
@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:food-chat;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class FoodChatFilterQueryTest {

    private static final PageRequest POPULAR = PageRequest.of(0, 20,
            Sort.by(Sort.Order.desc("wikipediaLanguages"), Sort.Order.asc("contentId")));

    @Autowired TestEntityManager em;
    @Autowired FoodRepository foodRepository;
    @Autowired FoodCategoryRepository foodCategoryRepository;
    @Autowired FoodTranslationRepository foodTranslationRepository;
    @Autowired ContentTranslationRepository contentTranslationRepository;

    private FoodService service;
    private Subcategory foodType;

    @BeforeEach
    void setUp() {
        service = new FoodService(foodRepository, foodCategoryRepository, foodTranslationRepository, contentTranslationRepository,
                mock(RecipeService.class), new TranslatedTitleLoader(contentTranslationRepository), mock(FoodSceneService.class));
        Category category = em.persist(Category.builder().code("FOOD").build());
        foodType = em.persist(Subcategory.builder().category(category).code("FOOD").build());
        em.getEntityManager().createNativeQuery("INSERT INTO food_category (code, sort_order, name_ko, name_en, name_zh, name_ja) VALUES "
                + "('STEW', 1, '찌개', 'Stews', '炖汤', 'チゲ'), ('STREET', 2, '길거리 음식', 'Street Food', '街头小吃', '屋台料理')").executeUpdate();
        FoodCategory stew = em.find(FoodCategory.class, "STEW");
        FoodCategory street = em.find(FoodCategory.class, "STREET");
        // 이름, 분류, 맵기, 돼지고기, 해산물, 위키백과 언어 수
        food("김치찌개", stew, 2, true, false, 30);
        food("순두부찌개", stew, 3, false, true, 20);
        food("된장찌개", stew, 1, false, false, 25);
        food("부대찌개", stew, 2, true, false, 10);
        food("맵기 모르는 찌개", stew, null, false, false, 50);
        food("떡볶이", street, 3, false, false, 60);
        food("붕어빵", street, 0, false, false, 5);
        food("어묵", street, 0, false, true, 15);
        em.flush();
        em.clear();
    }

    @Test
    void 맵기_범위는_DB_에서_걸고_맵기_정보가_없는_음식은_뺀다() {
        assertThat(names(new FoodListFilter(null, false, Set.of(), 2, null)))
                .containsExactly("떡볶이", "김치찌개", "순두부찌개", "부대찌개");
        assertThat(names(new FoodListFilter(null, false, Set.of(), null, 0))).containsExactly("어묵", "붕어빵");
    }

    @Test
    void 분류와_빼는_재료와_맵기를_함께_건다() {
        // 돼지고기 못 먹는 사람의 매운 찌개
        assertThat(names(new FoodListFilter("STEW", false, Set.of("PORK"), 2, null))).containsExactly("순두부찌개");
        // 해산물 알레르기가 있는 사람의 길거리 음식
        assertThat(names(new FoodListFilter("STREET", false, Set.of("SEAFOOD"), null, null))).containsExactly("떡볶이", "붕어빵");
    }

    @Test
    void 맵기_조건이_없으면_맵기_정보가_없는_음식도_나온다() {
        assertThat(names(new FoodListFilter("STEW", false, Set.of()))).containsExactly("맵기 모르는 찌개", "김치찌개", "된장찌개", "순두부찌개", "부대찌개");
    }

    private List<String> names(FoodListFilter filter) {
        return service.getFoods(POPULAR, filter, "ko").getContent().stream().map(FoodResponse::name).toList();
    }

    private void food(String name, FoodCategory category, Integer spice, boolean pork, boolean seafood, int wikipediaLanguages) {
        Content content = em.persist(Content.builder().subcategory(foodType).build());
        em.persist(Food.builder().content(content).externalFoodId(name).details(new Food.Details(
                name, null, category, spice, false, pork, false, seafood, null, null, null, null, null, null,
                null, null, null, null, null, wikipediaLanguages)).build());
    }
}
