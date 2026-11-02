package com.init.kwave.content;

import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.content.service.TranslatedTitleLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TranslatedTitleLoaderTest {

    @Mock
    private ContentTranslationRepository contentTranslationRepository;

    @InjectMocks
    private TranslatedTitleLoader loader;

    @Test
    void 요청_언어의_번역_제목을_중복_없이_한_번에_조회한다() {
        when(contentTranslationRepository.findByContentIdInAndLanguage(List.of(7, 8), "en")).thenReturn(List.of(
                ContentTranslation.builder().contentId(7).language("en").title("Fix me").build()));

        assertThat(loader.titles(List.of(7, 8, 7), "en")).containsOnlyKeys(7).containsEntry(7, "Fix me");
    }

    @Test
    void 한국어_요청이면_원문을_쓰므로_조회하지_않는다() {
        assertThat(loader.titles(List.of(7), "ko")).isEmpty();

        verify(contentTranslationRepository, never()).findByContentIdInAndLanguage(anyList(), any());
    }
}
