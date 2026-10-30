package com.init.kwave.video;

import com.init.kwave.content.entity.Content;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.video.dto.TranslationImportResult;
import com.init.kwave.video.entity.VideoCulturalBackground;
import com.init.kwave.video.repository.VideoCulturalBackgroundRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.VideoBackgroundTranslationCsvImportService;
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
class VideoBackgroundTranslationCsvImportServiceTest {

    private static final String HEADER = "tmdb_id,language,background_text,source\n";

    @Mock
    private ContentRepository contentRepository;

    @Mock
    private VideoRepository videoRepository;

    @Mock
    private VideoCulturalBackgroundRepository backgroundRepository;

    @InjectMocks
    private VideoBackgroundTranslationCsvImportService service;

    @TempDir
    Path tempDir;

    @Test
    void 번역이_없으면_새로_넣는다() throws IOException {
        givenVideo(496243L, 7);
        when(backgroundRepository.findByContentIdAndLanguage(7, "en")).thenReturn(Optional.empty());
        Path csv = writeCsv("496243,en,A banjiha (semi-basement home) symbolizes urban poverty.,machine\n");

        TranslationImportResult result = service.importBackgroundTranslationCsv(csv);

        ArgumentCaptor<VideoCulturalBackground> captor = ArgumentCaptor.forClass(VideoCulturalBackground.class);
        verify(backgroundRepository).save(captor.capture());
        assertThat(captor.getValue().getContentId()).isEqualTo(7);
        assertThat(captor.getValue().getLanguage()).isEqualTo("en");
        assertThat(captor.getValue().getBackgroundText()).startsWith("A banjiha");
        assertThat(result).isEqualTo(new TranslationImportResult(1, 1, 0, 0, 0, 0));
    }

    @Test
    void 이미_있는_번역은_새_값으로_바꾼다() throws IOException {
        givenVideo(496243L, 7);
        VideoCulturalBackground old = VideoCulturalBackground.builder()
                .contentId(7).language("ja").backgroundText("古い説明").build();
        when(backgroundRepository.findByContentIdAndLanguage(7, "ja")).thenReturn(Optional.of(old));
        Path csv = writeCsv("496243,ja,新しい説明,machine\n");

        TranslationImportResult result = service.importBackgroundTranslationCsv(csv);

        verify(backgroundRepository, never()).save(any());
        assertThat(old.getBackgroundText()).isEqualTo("新しい説明");
        assertThat(result).isEqualTo(new TranslationImportResult(1, 0, 1, 0, 0, 0));
    }

    @Test
    void 한국어와_모르는_언어는_건드리지_않는다() throws IOException {
        Path csv = writeCsv("496243,ko,한국어 원문,machine\n496243,fr,Texte,machine\n");

        TranslationImportResult result = service.importBackgroundTranslationCsv(csv);

        verify(backgroundRepository, never()).save(any());
        verify(backgroundRepository, never()).findByContentIdAndLanguage(any(), any());
        assertThat(result).isEqualTo(new TranslationImportResult(2, 0, 0, 2, 0, 0));
    }

    @Test
    void 설명이_비어_있으면_건너뛴다() throws IOException {
        Path csv = writeCsv("496243,en,  ,machine\n");

        TranslationImportResult result = service.importBackgroundTranslationCsv(csv);

        verify(backgroundRepository, never()).save(any());
        assertThat(result).isEqualTo(new TranslationImportResult(1, 0, 0, 0, 1, 0));
    }

    @Test
    void 영상을_찾을_수_없으면_건너뛴다() throws IOException {
        when(contentRepository.findByTmdbId(999L)).thenReturn(Optional.empty());
        Path csv = writeCsv("999,en,Text,machine\nabc,en,Text,machine\n");

        TranslationImportResult result = service.importBackgroundTranslationCsv(csv);

        verify(backgroundRepository, never()).save(any());
        assertThat(result).isEqualTo(new TranslationImportResult(2, 0, 0, 0, 0, 2));
    }

    @Test
    void 같은_작품의_여러_언어는_작품을_한_번만_찾는다() throws IOException {
        givenVideo(496243L, 7);
        when(backgroundRepository.findByContentIdAndLanguage(any(), any())).thenReturn(Optional.empty());
        Path csv = writeCsv("496243,en,Text,machine\n496243,zh,文本,machine\n496243,ja,テキスト,machine\n");

        TranslationImportResult result = service.importBackgroundTranslationCsv(csv);

        verify(contentRepository, times(1)).findByTmdbId(496243L);
        verify(backgroundRepository, times(3)).save(any());
        assertThat(result).isEqualTo(new TranslationImportResult(3, 3, 0, 0, 0, 0));
    }

    private void givenVideo(Long tmdbId, Integer contentId) {
        Content content = mock(Content.class);
        when(content.getContentId()).thenReturn(contentId);
        when(contentRepository.findByTmdbId(tmdbId)).thenReturn(Optional.of(content));
        when(videoRepository.existsById(contentId)).thenReturn(true);
    }

    private Path writeCsv(String rows) throws IOException {
        Path csv = tempDir.resolve("k_video_background_translation.csv");
        Files.writeString(csv, "﻿" + HEADER + rows, StandardCharsets.UTF_8);
        return csv;
    }
}
