package com.init.kwave.content;

import com.init.kwave.content.dto.ContentResponse;
import com.init.kwave.content.entity.Category;
import com.init.kwave.content.entity.CategoryTranslation;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.entity.SubcategoryTranslation;
import com.init.kwave.content.repository.CategoryTranslationRepository;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.content.repository.SubcategoryTranslationRepository;
import com.init.kwave.content.service.ContentService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContentServiceFallbackTest {

    private static final int CONTENT_ID = 1351;

    @Mock
    private ContentRepository contentRepository;
    @Mock
    private ContentTranslationRepository contentTranslationRepository;
    @Mock
    private ContentRelationRepository contentRelationRepository;
    @Mock
    private CategoryTranslationRepository categoryTranslationRepository;
    @Mock
    private SubcategoryTranslationRepository subcategoryTranslationRepository;

    @InjectMocks
    private ContentService contentService;

    @BeforeEach
    void setUp() {
        Content content = mock(Content.class);
        Subcategory subcategory = mock(Subcategory.class);
        Category category = mock(Category.class);
        lenient().when(content.getContentId()).thenReturn(CONTENT_ID);
        lenient().when(content.getSubcategory()).thenReturn(subcategory);
        lenient().when(subcategory.getSubcategoryId()).thenReturn(4);
        lenient().when(subcategory.getCode()).thenReturn("DRAMA");
        lenient().when(subcategory.getCategory()).thenReturn(category);
        lenient().when(category.getCategoryId()).thenReturn(1);
        lenient().when(category.getCode()).thenReturn("VIDEO");
        lenient().when(contentRepository.findById(CONTENT_ID)).thenReturn(Optional.of(content));
        lenient().when(contentTranslationRepository.findByContentIdAndLanguage(anyInt(), anyString())).thenReturn(Optional.empty());
        lenient().when(subcategoryTranslationRepository.findBySubcategoryIdAndLanguage(anyInt(), anyString())).thenReturn(Optional.empty());
        lenient().when(categoryTranslationRepository.findByCategoryIdAndLanguage(anyInt(), anyString())).thenReturn(Optional.empty());
    }

    @Test
    void 요청_언어_번역이_있으면_그대로_쓴다() {
        givenTranslation("en", "Squid Game", "Survival");

        ContentResponse response = contentService.getContent(CONTENT_ID, "en");

        assertThat(response.title()).isEqualTo("Squid Game");
        assertThat(response.description()).isEqualTo("Survival");
        assertThat(response.resolvedLanguage()).isEqualTo("en");
    }

    @Test
    void 요청_언어_번역이_없으면_한국어로_대신한다() {
        givenTranslation("ko", "오징어 게임", "서바이벌");

        ContentResponse response = contentService.getContent(CONTENT_ID, "en");

        assertThat(response.title()).isEqualTo("오징어 게임");
        assertThat(response.description()).isEqualTo("서바이벌");
        assertThat(response.resolvedLanguage()).isEqualTo("ko");
    }

    @Test
    void 번역이_하나도_없으면_원래_제목을_쓴다() {
        when(contentRepository.findOriginalTitle(CONTENT_ID)).thenReturn(Optional.of("Way Back Then"));

        ContentResponse response = contentService.getContent(CONTENT_ID, "ja");

        assertThat(response.title()).isEqualTo("Way Back Then");
        assertThat(response.description()).isNull();
        assertThat(response.resolvedLanguage()).isEqualTo(ContentService.ORIGINAL_LANGUAGE);
    }

    @Test
    void 카테고리_이름은_요청_언어_한국어_코드_순으로_대신한다() {
        SubcategoryTranslation subKo = mock(SubcategoryTranslation.class);
        when(subKo.getName()).thenReturn("드라마");
        when(subcategoryTranslationRepository.findBySubcategoryIdAndLanguage(4, "ko")).thenReturn(Optional.of(subKo));

        ContentResponse response = contentService.getContent(CONTENT_ID, "zh");

        assertThat(response.subcategory().name()).isEqualTo("드라마");
        assertThat(response.subcategory().category().name()).isEqualTo("VIDEO");
    }

    @Test
    void 콘텐츠가_없으면_404_예외() {
        when(contentRepository.findById(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> contentService.getContent(999, "ko"))
                .isInstanceOf(EntityNotFoundException.class);
    }

    private void givenTranslation(String language, String title, String description) {
        ContentTranslation translation = mock(ContentTranslation.class);
        when(translation.getTitle()).thenReturn(title);
        when(translation.getDescription()).thenReturn(description);
        when(translation.getLanguage()).thenReturn(language);
        when(contentTranslationRepository.findByContentIdAndLanguage(CONTENT_ID, language)).thenReturn(Optional.of(translation));
    }
}
