package com.init.kwave.video;

import com.init.kwave.content.entity.Content;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.video.dto.FamousLineTranslationImportResult;
import com.init.kwave.video.entity.FamousLine;
import com.init.kwave.video.entity.FamousLineTranslation;
import com.init.kwave.video.repository.FamousLineRepository;
import com.init.kwave.video.repository.FamousLineTranslationRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.FamousLineTranslationCsvImportService;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FamousLineTranslationCsvImportServiceTest {

    private static final String HEADER = "tmdb_id,line_order,language,line_text,source\n";

    @Mock
    private ContentRepository contentRepository;
    @Mock
    private VideoRepository videoRepository;
    @Mock
    private FamousLineRepository famousLineRepository;
    @Mock
    private FamousLineTranslationRepository translationRepository;

    @InjectMocks
    private FamousLineTranslationCsvImportService service;

    @TempDir
    Path tempDir;

    @Test
    void 작품과_순번으로_원문_대사를_찾아_번역을_넣는다() throws IOException {
        givenVideo(670L, 12);
        givenLine(12, 2, 41);
        when(translationRepository.findByLineIdAndLanguage(41, "en")).thenReturn(Optional.empty());

        FamousLineTranslationImportResult result = service.importTranslationCsv(
                writeCsv("670,2,en,\"Laugh, and the world laughs with you.\",machine\n"));

        ArgumentCaptor<FamousLineTranslation> captor = ArgumentCaptor.forClass(FamousLineTranslation.class);
        verify(translationRepository).save(captor.capture());
        assertThat(captor.getValue().getLineId()).isEqualTo(41);
        assertThat(captor.getValue().getLanguage()).isEqualTo("en");
        assertThat(captor.getValue().getLineText()).isEqualTo("Laugh, and the world laughs with you.");
        assertThat(result).isEqualTo(new FamousLineTranslationImportResult(1, 1, 0, 0, 0, 0, 0));
    }

    @Test
    void 이미_있는_번역은_새_값으로_바꾼다() throws IOException {
        givenVideo(670L, 12);
        givenLine(12, 1, 40);
        FamousLineTranslation old = FamousLineTranslation.builder().lineId(40).language("ja").lineText("古い").build();
        when(translationRepository.findByLineIdAndLanguage(40, "ja")).thenReturn(Optional.of(old));

        FamousLineTranslationImportResult result = service.importTranslationCsv(writeCsv("670,1,ja,誰だ、お前は？,machine\n"));

        verify(translationRepository, never()).save(any());
        assertThat(old.getLineText()).isEqualTo("誰だ、お前は？");
        assertThat(result).isEqualTo(new FamousLineTranslationImportResult(1, 0, 1, 0, 0, 0, 0));
    }

    @Test
    void 한국어_빈_번역_영상_없음_원문_대사_없음은_건너뛴다() throws IOException {
        givenVideo(670L, 12);
        when(famousLineRepository.findByContentIdAndLineOrder(12, 3)).thenReturn(Optional.empty());
        when(contentRepository.findByTmdbId(999L)).thenReturn(Optional.empty());

        FamousLineTranslationImportResult result = service.importTranslationCsv(writeCsv("""
                670,1,ko,누구냐 넌?,machine
                670,1,en,  ,machine
                999,1,en,Text,machine
                670,3,en,No such line,machine
                670,x,zh,文本,machine
                """));

        verify(translationRepository, never()).save(any());
        assertThat(result).isEqualTo(new FamousLineTranslationImportResult(5, 0, 0, 1, 1, 1, 2));
    }

    private void givenVideo(Long tmdbId, Integer contentId) {
        Content content = mock(Content.class);
        when(content.getContentId()).thenReturn(contentId);
        when(contentRepository.findByTmdbId(tmdbId)).thenReturn(Optional.of(content));
        when(videoRepository.existsById(contentId)).thenReturn(true);
    }

    private void givenLine(Integer contentId, Integer lineOrder, Integer lineId) {
        FamousLine line = mock(FamousLine.class);
        when(line.getLineId()).thenReturn(lineId);
        when(famousLineRepository.findByContentIdAndLineOrder(contentId, lineOrder)).thenReturn(Optional.of(line));
    }

    private Path writeCsv(String rows) throws IOException {
        Path csv = tempDir.resolve("k_video_famous_line_translation.csv");
        Files.writeString(csv, "﻿" + HEADER + rows, StandardCharsets.UTF_8);
        return csv;
    }
}
