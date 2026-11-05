package com.init.kwave.food;

import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.food.dto.FoodTranslationImportResult;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.entity.FoodTranslation;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.food.repository.FoodTranslationRepository;
import com.init.kwave.food.service.FoodTranslationCsvImportService;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FoodTranslationCsvImportServiceTest {

    private static final String HEADER = "food_id,language,name,description,ingredients,taste,how_to_eat,source\n";
    private static final int CONTENT_ID = 501;

    @Mock
    private FoodRepository foodRepository;
    @Mock
    private ContentTranslationRepository contentTranslationRepository;
    @Mock
    private FoodTranslationRepository foodTranslationRepository;

    @InjectMocks
    private FoodTranslationCsvImportService service;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        Food food = mock(Food.class);
        when(food.getExternalFoodId()).thenReturn("F001");
        when(food.getContentId()).thenReturn(CONTENT_ID);
        when(foodRepository.findAll()).thenReturn(List.of(food));
        when(contentTranslationRepository.findByContentIdAndLanguage(any(), any())).thenReturn(Optional.empty());
        when(foodTranslationRepository.findByContentIdAndLanguage(any(), any())).thenReturn(Optional.empty());
    }

    @Test
    void 한국어를_포함해_이름_소개는_content_translation_나머지는_food_translation_에_넣는다() throws IOException {
        FoodTranslationImportResult result = service.importTranslationCsv(writeCsv("""
                F001,ko,비빔밥,밥 위에 나물을 올린 음식,"밥, 나물",고소하다,비벼 먹는다,machine
                F001,en,Bibimbap,Rice topped with vegetables,"rice, vegetables",savory,mix it,machine
                """));

        ArgumentCaptor<ContentTranslation> texts = ArgumentCaptor.forClass(ContentTranslation.class);
        verify(contentTranslationRepository, times(2)).save(texts.capture());
        assertThat(texts.getAllValues()).extracting(ContentTranslation::getLanguage, ContentTranslation::getTitle)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("ko", "비빔밥"),
                        org.assertj.core.groups.Tuple.tuple("en", "Bibimbap"));
        ArgumentCaptor<FoodTranslation> details = ArgumentCaptor.forClass(FoodTranslation.class);
        verify(foodTranslationRepository, times(2)).save(details.capture());
        assertThat(details.getAllValues().get(1).getIngredients()).isEqualTo("rice, vegetables");
        assertThat(details.getAllValues().get(1).getContentId()).isEqualTo(CONTENT_ID);
        assertThat(result).isEqualTo(new FoodTranslationImportResult(2, 2, 0, 0, 0, 0));
    }

    @Test
    void 이미_있는_글은_새_값으로_바꾼다() throws IOException {
        ContentTranslation text = ContentTranslation.builder().contentId(CONTENT_ID).language("ja").title("旧").build();
        FoodTranslation details = FoodTranslation.builder().contentId(CONTENT_ID).language("ja").taste("旧").build();
        when(contentTranslationRepository.findByContentIdAndLanguage(CONTENT_ID, "ja")).thenReturn(Optional.of(text));
        when(foodTranslationRepository.findByContentIdAndLanguage(CONTENT_ID, "ja")).thenReturn(Optional.of(details));

        FoodTranslationImportResult result = service.importTranslationCsv(writeCsv(
                "F001,ja,ビビンバ,説明,材料,香ばしい,混ぜる,machine\n"));

        assertThat(text.getTitle()).isEqualTo("ビビンバ");
        assertThat(details.getTaste()).isEqualTo("香ばしい");
        verify(contentTranslationRepository, never()).save(any());
        assertThat(result).isEqualTo(new FoodTranslationImportResult(1, 0, 1, 0, 0, 0));
    }

    @Test
    void 모르는_언어_빈_이름_없는_음식은_건너뛴다() throws IOException {
        FoodTranslationImportResult result = service.importTranslationCsv(writeCsv("""
                F001,fr,Bibimbap,,,,,machine
                F001,en,,desc,,,,machine
                F999,en,Tteokbokki,desc,,,,machine
                """));

        verify(contentTranslationRepository, never()).save(any());
        assertThat(result).isEqualTo(new FoodTranslationImportResult(3, 0, 0, 1, 1, 1));
    }

    private Path writeCsv(String rows) throws IOException {
        Path path = tempDir.resolve("k_food_translation.csv");
        Files.writeString(path, "﻿" + HEADER + rows, StandardCharsets.UTF_8);
        return path;
    }
}
