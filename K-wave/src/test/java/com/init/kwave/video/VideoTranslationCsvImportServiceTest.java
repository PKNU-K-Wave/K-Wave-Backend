package com.init.kwave.video;

import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.video.dto.TranslationImportResult;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.VideoTranslationCsvImportService;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VideoTranslationCsvImportServiceTest {

    private static final String HEADER = "tmdb_id,language,title,description,source\n";

    @Mock
    private ContentRepository contentRepository;

    @Mock
    private VideoRepository videoRepository;

    @Mock
    private ContentTranslationRepository contentTranslationRepository;

    @InjectMocks
    private VideoTranslationCsvImportService service;

    @TempDir
    Path tempDir;

    @Test
    void 번역이_없으면_새로_넣는다() throws IOException {
        givenVideo(496243L, 7);
        when(contentTranslationRepository.findByContentIdAndLanguage(7, "en")).thenReturn(Optional.empty());
        Path csv = writeCsv("496243,en,Parasite,All unemployed,tmdb\n");

        TranslationImportResult result = service.importTranslationCsv(csv);

        ArgumentCaptor<ContentTranslation> captor = ArgumentCaptor.forClass(ContentTranslation.class);
        verify(contentTranslationRepository).save(captor.capture());
        assertThat(captor.getValue().getContentId()).isEqualTo(7);
        assertThat(captor.getValue().getLanguage()).isEqualTo("en");
        assertThat(captor.getValue().getTitle()).isEqualTo("Parasite");
        assertThat(captor.getValue().getDescription()).isEqualTo("All unemployed");
        assertThat(result).isEqualTo(new TranslationImportResult(1, 1, 0, 0, 0, 0));
    }

    @Test
    void 이미_있는_번역은_새_값으로_바꾼다() throws IOException {
        givenVideo(496243L, 7);
        ContentTranslation old = ContentTranslation.builder()
                .contentId(7).language("ja").title("旧タイトル").description("旧").build();
        when(contentTranslationRepository.findByContentIdAndLanguage(7, "ja")).thenReturn(Optional.of(old));
        Path csv = writeCsv("496243,ja,パラサイト 半地下の家族,,tmdb\n");

        TranslationImportResult result = service.importTranslationCsv(csv);

        verify(contentTranslationRepository, never()).save(any());
        assertThat(old.getTitle()).isEqualTo("パラサイト 半地下の家族");
        assertThat(old.getDescription()).isNull();
        assertThat(result).isEqualTo(new TranslationImportResult(1, 0, 1, 0, 0, 0));
    }

    @Test
    void 한국어와_모르는_언어는_건드리지_않는다() throws IOException {
        Path csv = writeCsv("496243,ko,기생충,설명,tmdb\n496243,fr,Parasite,,tmdb\n");

        TranslationImportResult result = service.importTranslationCsv(csv);

        verify(contentTranslationRepository, never()).save(any());
        verify(contentTranslationRepository, never()).findByContentIdAndLanguage(any(), any());
        assertThat(result).isEqualTo(new TranslationImportResult(2, 0, 0, 2, 0, 0));
    }

    @Test
    void 제목이_비어_있으면_건너뛴다() throws IOException {
        Path csv = writeCsv("496243,en,  ,설명만 있음,tmdb\n");

        TranslationImportResult result = service.importTranslationCsv(csv);

        verify(contentTranslationRepository, never()).save(any());
        assertThat(result).isEqualTo(new TranslationImportResult(1, 0, 0, 0, 1, 0));
    }

    @Test
    void 영상을_찾을_수_없으면_건너뛴다() throws IOException {
        when(contentRepository.findByTmdbId(999L)).thenReturn(Optional.empty());
        Path csv = writeCsv("999,en,Unknown,,tmdb\nabc,en,Broken,,tmdb\n");

        TranslationImportResult result = service.importTranslationCsv(csv);

        verify(contentTranslationRepository, never()).save(any());
        assertThat(result).isEqualTo(new TranslationImportResult(2, 0, 0, 0, 0, 2));
    }

    @Test
    void 같은_작품의_여러_언어는_작품을_한_번만_찾는다() throws IOException {
        givenVideo(496243L, 7);
        when(contentTranslationRepository.findByContentIdAndLanguage(any(), any())).thenReturn(Optional.empty());
        Path csv = writeCsv("496243,en,Parasite,,tmdb\n496243,zh,寄生虫,,tmdb\n496243,ja,パラサイト,,tmdb\n");

        TranslationImportResult result = service.importTranslationCsv(csv);

        verify(contentRepository, times(1)).findByTmdbId(496243L);
        verify(contentTranslationRepository, times(3)).save(any());
        assertThat(result).isEqualTo(new TranslationImportResult(3, 3, 0, 0, 0, 0));
    }

    private void givenVideo(Long tmdbId, Integer contentId) {
        Content content = mock(Content.class);
        when(content.getContentId()).thenReturn(contentId);
        when(contentRepository.findByTmdbId(tmdbId)).thenReturn(Optional.of(content));
        when(videoRepository.existsById(contentId)).thenReturn(true);
    }

    private Path writeCsv(String rows) throws IOException {
        Path csv = tempDir.resolve("k_video_translation.csv");
        Files.writeString(csv, "﻿" + HEADER + rows, StandardCharsets.UTF_8);
        return csv;
    }
}
