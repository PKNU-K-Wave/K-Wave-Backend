package com.init.kwave.content;

import com.init.kwave.content.dto.TitleTranslationImportResult;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.content.service.TitleTranslationCsvImporter;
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
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TitleTranslationCsvImporterTest {

    private static final String HEADER = "music_id,language,title,source\n";
    private static final Map<String, Integer> CONTENT_IDS = Map.of("M00002", 7, "M00003", 8);

    @Mock
    private ContentTranslationRepository contentTranslationRepository;

    @InjectMocks
    private TitleTranslationCsvImporter importer;

    @TempDir
    Path tempDir;

    @Test
    void 번역이_없으면_새로_넣는다() throws IOException {
        when(contentTranslationRepository.findByContentIdInAndLanguage(anyList(), anyString())).thenReturn(List.of());
        when(contentTranslationRepository.save(any(ContentTranslation.class))).thenAnswer(inv -> inv.getArgument(0));

        TitleTranslationImportResult result = importer.importCsv(
                writeCsv("M00002,en,Fix me,itunes_us\n"), "music_id", "title", CONTENT_IDS);

        ArgumentCaptor<ContentTranslation> captor = ArgumentCaptor.forClass(ContentTranslation.class);
        verify(contentTranslationRepository).save(captor.capture());
        assertThat(captor.getValue().getContentId()).isEqualTo(7);
        assertThat(captor.getValue().getLanguage()).isEqualTo("en");
        assertThat(captor.getValue().getTitle()).isEqualTo("Fix me");
        assertThat(result).isEqualTo(new TitleTranslationImportResult(1, 1, 0, 0, 0, 0));
    }

    @Test
    void 이미_있으면_제목만_바꾸고_설명은_그대로_둔다() throws IOException {
        ContentTranslation existing = ContentTranslation.builder()
                .contentId(7).language("en").title("Old").description("keep me").build();
        when(contentTranslationRepository.findByContentIdInAndLanguage(anyList(), anyString()))
                .thenReturn(List.of(existing));

        TitleTranslationImportResult result = importer.importCsv(
                writeCsv("M00002,en,Fix me,itunes_us\n"), "music_id", "title", CONTENT_IDS);

        assertThat(existing.getTitle()).isEqualTo("Fix me");
        assertThat(existing.getDescription()).isEqualTo("keep me");
        verify(contentTranslationRepository, never()).save(any());
        assertThat(result).isEqualTo(new TitleTranslationImportResult(1, 0, 1, 0, 0, 0));
    }

    @Test
    void 한국어나_모르는_언어_빈_제목_대상_없음은_건너뛴다() throws IOException {
        TitleTranslationImportResult result = importer.importCsv(writeCsv(
                "M00002,ko,고쳐주세요,itunes_kr\n"
                        + "M00002,fr,Répare-moi,itunes_fr\n"
                        + "M00002,ja,  ,itunes_jp\n"
                        + "M99999,en,Unknown,itunes_us\n"),
                "music_id", "title", CONTENT_IDS);

        verify(contentTranslationRepository, never()).save(any());
        assertThat(result).isEqualTo(new TitleTranslationImportResult(4, 0, 0, 2, 1, 1));
    }

    @Test
    void 같은_CSV에_같은_대상_언어가_두_번_나오면_한_번만_넣고_갱신한다() throws IOException {
        when(contentTranslationRepository.findByContentIdInAndLanguage(anyList(), anyString())).thenReturn(List.of());
        when(contentTranslationRepository.save(any(ContentTranslation.class))).thenAnswer(inv -> inv.getArgument(0));

        TitleTranslationImportResult result = importer.importCsv(
                writeCsv("M00002,zh,夜,itunes_cn\nM00002,zh,夜曲,itunes_tw\n"), "music_id", "title", CONTENT_IDS);

        verify(contentTranslationRepository, times(1)).save(any());
        assertThat(result).isEqualTo(new TitleTranslationImportResult(2, 1, 1, 0, 0, 0));
    }

    @Test
    void 이름_칸을_쓰는_아티스트_CSV도_읽는다() throws IOException {
        when(contentTranslationRepository.findByContentIdInAndLanguage(anyList(), anyString())).thenReturn(List.of());
        when(contentTranslationRepository.save(any(ContentTranslation.class))).thenAnswer(inv -> inv.getArgument(0));
        Path csv = tempDir.resolve("artist.csv");
        Files.writeString(csv, "artist_id,language,name,source\nA0003,ja,東方神起,itunes_jp\n", StandardCharsets.UTF_8);

        TitleTranslationImportResult result = importer.importCsv(csv, "artist_id", "name", Map.of("A0003", 30));

        ArgumentCaptor<ContentTranslation> captor = ArgumentCaptor.forClass(ContentTranslation.class);
        verify(contentTranslationRepository).save(captor.capture());
        assertThat(captor.getValue().getContentId()).isEqualTo(30);
        assertThat(captor.getValue().getTitle()).isEqualTo("東方神起");
        assertThat(result.inserted()).isEqualTo(1);
    }

    private Path writeCsv(String rows) throws IOException {
        Path csv = tempDir.resolve("song_translation.csv");
        Files.writeString(csv, HEADER + rows, StandardCharsets.UTF_8);
        return csv;
    }
}
