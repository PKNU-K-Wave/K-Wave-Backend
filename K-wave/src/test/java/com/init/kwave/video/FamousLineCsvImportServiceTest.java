package com.init.kwave.video;

import com.init.kwave.content.entity.Content;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.video.dto.FamousLineImportResult;
import com.init.kwave.video.entity.FamousLine;
import com.init.kwave.video.repository.FamousLineRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.FamousLineCsvImportService;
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
class FamousLineCsvImportServiceTest {

    private static final String HEADER = "작품_ID,제목,순번,명대사,화자_배역,배우,상황설명,출처_URL,검증\n";

    @Mock
    private ContentRepository contentRepository;
    @Mock
    private VideoRepository videoRepository;
    @Mock
    private FamousLineRepository famousLineRepository;

    @InjectMocks
    private FamousLineCsvImportService service;

    @TempDir
    Path tempDir;

    @Test
    void 처음_보는_대사는_작품과_순번으로_넣고_같은_작품은_한_번만_찾는다() throws IOException {
        givenVideo(670L, 12);
        when(famousLineRepository.findByContentIdAndLineOrder(any(), any())).thenReturn(Optional.empty());
        Path csv = writeCsv("""
                670,올드보이,1,누구냐 넌?,오대수,최민식,설명,https://news,검증완료
                670,올드보이,2,"웃어라, 온 세상이 너와 함께 웃을 것이다",이우진,유지태,설명,https://news,수정
                """);

        FamousLineImportResult result = service.importFamousLineCsv(csv);

        ArgumentCaptor<FamousLine> captor = ArgumentCaptor.forClass(FamousLine.class);
        verify(famousLineRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(FamousLine::getLineOrder).containsExactly(1, 2);
        assertThat(captor.getAllValues().get(1).getLineText()).isEqualTo("웃어라, 온 세상이 너와 함께 웃을 것이다");
        assertThat(captor.getAllValues()).extracting(FamousLine::getContentId).containsOnly(12);
        verify(contentRepository, times(1)).findByTmdbId(670L);
        assertThat(result).isEqualTo(new FamousLineImportResult(2, 2, 0, 0, 0, 0));
    }

    @Test
    void 같은_작품_같은_순번이_이미_있으면_대사만_새_값으로_바꾼다() throws IOException {
        givenVideo(333L, 5);
        FamousLine old = FamousLine.builder().contentId(5).lineOrder(1).lineText("옛 대사").build();
        when(famousLineRepository.findByContentIdAndLineOrder(5, 1)).thenReturn(Optional.of(old));
        Path csv = writeCsv("333,대장금,1,그냥 홍시 맛이 나서 홍시라 생각한 것이온데,서장금,조정은,설명,https://news,검증완료\n");

        FamousLineImportResult result = service.importFamousLineCsv(csv);

        verify(famousLineRepository, never()).save(any());
        assertThat(old.getLineText()).isEqualTo("그냥 홍시 맛이 나서 홍시라 생각한 것이온데");
        assertThat(result).isEqualTo(new FamousLineImportResult(1, 0, 1, 0, 0, 0));
    }

    @Test
    void 대사가_비었거나_순번이_잘못됐거나_영상이_없으면_건너뛴다() throws IOException {
        when(contentRepository.findByTmdbId(999L)).thenReturn(Optional.empty());
        Path csv = writeCsv("""
                670,올드보이,1,  ,오대수,최민식,설명,https://news,검증완료
                670,올드보이,0,대사,오대수,최민식,설명,https://news,검증완료
                670,올드보이,,대사,오대수,최민식,설명,https://news,검증완료
                999,없는 작품,1,대사,배역,배우,설명,https://news,검증완료
                """);

        FamousLineImportResult result = service.importFamousLineCsv(csv);

        verify(famousLineRepository, never()).save(any());
        assertThat(result).isEqualTo(new FamousLineImportResult(4, 0, 0, 1, 1, 2));
    }

    private void givenVideo(Long tmdbId, Integer contentId) {
        Content content = mock(Content.class);
        when(content.getContentId()).thenReturn(contentId);
        when(contentRepository.findByTmdbId(tmdbId)).thenReturn(Optional.of(content));
        when(videoRepository.existsById(contentId)).thenReturn(true);
    }

    private Path writeCsv(String rows) throws IOException {
        Path csv = tempDir.resolve("k_video_famous_line.csv");
        Files.writeString(csv, "﻿" + HEADER + rows, StandardCharsets.UTF_8);
        return csv;
    }
}
