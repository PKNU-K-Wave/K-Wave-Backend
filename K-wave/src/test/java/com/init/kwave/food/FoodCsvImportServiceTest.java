package com.init.kwave.food;

import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.SubcategoryRepository;
import com.init.kwave.food.dto.FoodImportResult;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.entity.FoodCategory;
import com.init.kwave.food.repository.FoodCategoryRepository;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.food.service.FoodCsvImportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
// 공통 준비(분류·세부유형)는 건너뛰는 테스트에서 쓰이지 않으므로 느슨하게 둔다
@MockitoSettings(strictness = Strictness.LENIENT)
class FoodCsvImportServiceTest {

    private static final String HEADER = "food_id,name,name_romanized,name_en,name_ja,name_zh,category_code,spice_level,"
            + "is_vegetarian,contains_pork,contains_beef,contains_seafood,serving_size_g,calories_kcal,carbohydrate_g,"
            + "protein_g,fat_g,sodium_mg,image_url,image_author,image_license,image_source_url,wikidata_id,"
            + "wikipedia_languages,nutrition_food_code\n";
    private static final String KIMCHI_JJIGAE = "F065,김치찌개,Kimchi-jjigae,Kimchi-jjigae,キムチチゲ,泡菜锅,STEW,2,N,Y,N,N,"
            + "400,244.0,11.9,15.1,15.0,1964.0,https://img/k.jpg,avlxyz,CC BY-SA 2.0,https://commons/k,Q701756,21,D1\n";

    @Mock
    private FoodRepository foodRepository;
    @Mock
    private FoodCategoryRepository foodCategoryRepository;
    @Mock
    private ContentRepository contentRepository;
    @Mock
    private SubcategoryRepository subcategoryRepository;

    @InjectMocks
    private FoodCsvImportService service;

    @TempDir
    Path tempDir;

    private FoodCategory stew;

    @BeforeEach
    void setUp() {
        stew = mock(FoodCategory.class);
        when(stew.getCode()).thenReturn("STEW");
        when(foodCategoryRepository.findAll()).thenReturn(List.of(stew));
        when(subcategoryRepository.findByCode("FOOD")).thenReturn(Optional.of(mock(Subcategory.class)));
        when(contentRepository.save(any(Content.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void 처음_보는_음식은_FOOD_콘텐츠와_함께_만든다() throws IOException {
        when(foodRepository.findByExternalFoodId("F065")).thenReturn(Optional.empty());

        FoodImportResult result = service.importFoodCsv(writeCsv(KIMCHI_JJIGAE));

        ArgumentCaptor<Food> captor = ArgumentCaptor.forClass(Food.class);
        verify(foodRepository).save(captor.capture());
        Food food = captor.getValue();
        assertThat(food.getExternalFoodId()).isEqualTo("F065");
        assertThat(food.getName()).isEqualTo("김치찌개");
        assertThat(food.getCategory()).isSameAs(stew);
        assertThat(food.getSpiceLevel()).isEqualTo(2);
        assertThat(food.getContainsPork()).isTrue();
        assertThat(food.getIsVegetarian()).isFalse();
        assertThat(food.getServingSizeG()).isEqualTo(400);
        assertThat(food.getSodiumMg()).isEqualByComparingTo(new BigDecimal("1964.0"));
        assertThat(food.getWikipediaLanguages()).isEqualTo(21);
        assertThat(result).isEqualTo(new FoodImportResult(1, 1, 0, 0));
    }

    @Test
    void 이미_있는_음식은_CSV_값으로_덮어쓴다() throws IOException {
        Food existing = Food.builder().externalFoodId("F065").details(details("옛 이름")).build();
        when(foodRepository.findByExternalFoodId("F065")).thenReturn(Optional.of(existing));

        FoodImportResult result = service.importFoodCsv(writeCsv(KIMCHI_JJIGAE));

        assertThat(existing.getName()).isEqualTo("김치찌개");
        assertThat(existing.getCaloriesKcal()).isEqualByComparingTo(new BigDecimal("244.0"));
        verify(contentRepository, never()).save(any());
        assertThat(result).isEqualTo(new FoodImportResult(1, 0, 1, 0));
    }

    @Test
    void id_이름이_비었거나_모르는_분류면_건너뛴다() throws IOException {
        FoodImportResult result = service.importFoodCsv(writeCsv("""
                ,김치찌개,,,,,STEW,2,N,Y,N,N,,,,,,,,,,,,0,
                F001,,,,,,STEW,2,N,Y,N,N,,,,,,,,,,,,0,
                F002,피자,,,,,PIZZA,0,Y,N,N,N,,,,,,,,,,,,0,
                """));

        verify(foodRepository, never()).save(any());
        assertThat(result).isEqualTo(new FoodImportResult(3, 0, 0, 3));
    }

    private Food.Details details(String name) {
        return new Food.Details(name, null, stew, 0, false, false, false, false, null,
                null, null, null, null, null, null, null, null, null, null, 0);
    }

    private Path writeCsv(String rows) throws IOException {
        Path path = tempDir.resolve("k_food.csv");
        Files.writeString(path, "﻿" + HEADER + rows, StandardCharsets.UTF_8);
        return path;
    }
}
