package com.init.kwave.video;

import com.init.kwave.content.entity.Content;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.video.dto.BackgroundImportResult;
import com.init.kwave.video.entity.VideoCulturalBackground;
import com.init.kwave.video.repository.VideoCulturalBackgroundRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.VideoBackgroundCsvImportService;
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
class VideoBackgroundCsvImportServiceTest {

    private static final String HEADER = "작품_ID,제목,유형,한국적_배경_설명\n";

    @Mock
    private ContentRepository contentRepository;

    @Mock
    private VideoRepository videoRepository;

    @Mock
    private VideoCulturalBackgroundRepository backgroundRepository;

    @InjectMocks
    private VideoBackgroundCsvImportService service;

    @TempDir
    Path tempDir;

    @Test
    void 영상이_있는_행은_한국어_배경으로_저장한다() throws IOException {
        givenVideo(100L, 7);
        Path csv = writeCsv("100,휴민트,영화,분단 현실을 이해하는 배경\n");

        BackgroundImportResult result = service.importBackgroundCsv(csv);

        ArgumentCaptor<VideoCulturalBackground> captor = ArgumentCaptor.forClass(VideoCulturalBackground.class);
        verify(backgroundRepository).save(captor.capture());
        assertThat(captor.getValue().getContentId()).isEqualTo(7);
        assertThat(captor.getValue().getLanguage()).isEqualTo("ko");
        assertThat(captor.getValue().getBackgroundText()).isEqualTo("분단 현실을 이해하는 배경");
        assertThat(result).isEqualTo(new BackgroundImportResult(1, 1, 0, 0, 0));
    }

    @Test
    void 설명이_비어_있으면_건너뛴다() throws IOException {
        Path csv = writeCsv("100,휴민트,영화,  \n");

        BackgroundImportResult result = service.importBackgroundCsv(csv);

        verify(backgroundRepository, never()).save(any());
        assertThat(result).isEqualTo(new BackgroundImportResult(1, 0, 1, 0, 0));
    }

    @Test
    void 작품을_찾을_수_없으면_건너뛴다() throws IOException {
        when(contentRepository.findByTmdbId(999L)).thenReturn(Optional.empty());
        Path csv = writeCsv("999,없는작품,영화,배경 설명\n");

        BackgroundImportResult result = service.importBackgroundCsv(csv);

        verify(backgroundRepository, never()).save(any());
        assertThat(result).isEqualTo(new BackgroundImportResult(1, 0, 0, 1, 0));
    }

    @Test
    void 작품_ID가_숫자가_아니면_건너뛴다() throws IOException {
        Path csv = writeCsv("abc,이상한행,영화,배경 설명\n");

        BackgroundImportResult result = service.importBackgroundCsv(csv);

        verify(backgroundRepository, never()).save(any());
        assertThat(result.skippedNoVideo()).isEqualTo(1);
    }

    @Test
    void 이미_있는_배경은_건너뛴다() throws IOException {
        givenVideo(100L, 7);
        when(backgroundRepository.existsByContentIdAndLanguage(7, "ko")).thenReturn(true);
        Path csv = writeCsv("100,휴민트,영화,배경 설명\n");

        BackgroundImportResult result = service.importBackgroundCsv(csv);

        verify(backgroundRepository, never()).save(any());
        assertThat(result).isEqualTo(new BackgroundImportResult(1, 0, 0, 0, 1));
    }

    private void givenVideo(Long tmdbId, Integer contentId) {
        Content content = mock(Content.class);
        when(content.getContentId()).thenReturn(contentId);
        when(contentRepository.findByTmdbId(tmdbId)).thenReturn(Optional.of(content));
        when(videoRepository.existsById(contentId)).thenReturn(true);
    }

    private Path writeCsv(String rows) throws IOException {
        Path csv = tempDir.resolve("background.csv");
        Files.writeString(csv, HEADER + rows, StandardCharsets.UTF_8);
        return csv;
    }
}
