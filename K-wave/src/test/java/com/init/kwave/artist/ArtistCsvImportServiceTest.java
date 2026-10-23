package com.init.kwave.artist;

import com.init.kwave.artist.dto.ArtistBulkImportResult;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.artist.repository.MemberRepository;
import com.init.kwave.artist.service.ArtistCsvImportService;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.SubcategoryRepository;
import org.junit.jupiter.api.BeforeEach;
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

// 헤더 기반(CSVReaderHeaderAware) 파싱이라, 실제 서비스가 읽는 컬럼만 있으면 되고 순서는 무관하다.
@ExtendWith(MockitoExtension.class)
class ArtistCsvImportServiceTest {

    private static final String HEADER =
            "artist_id,artist_name,fandom_name,instagram_official,profile_image,group_or_solo,"
                    + "itunes_id,generation,debut_year,agency,genres,description,fandom_culture,track_total,needs_text\n";

    @Mock
    private ArtistRepository artistRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private ContentRepository contentRepository;
    @Mock
    private SubcategoryRepository subcategoryRepository;

    @InjectMocks
    private ArtistCsvImportService service;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        when(subcategoryRepository.findByCode("ARTIST")).thenReturn(Optional.of(mock(Subcategory.class)));
    }

    @Test
    void 새_필드를_포함해서_적재한다() throws IOException {
        when(artistRepository.existsByExternalArtistId("A0001")).thenReturn(false);
        when(contentRepository.save(any(Content.class))).thenReturn(mock(Content.class));
        when(artistRepository.save(any(Artist.class))).thenAnswer(inv -> inv.getArgument(0));

        String row = "A0001,H.O.T,,,,"
                + "그룹,4691436,1세대,1996,SM엔터테인먼트,\"K-Pop, Dance\",아티스트소개,팬덤문화,80,N\n";
        ArtistBulkImportResult result = service.importAllArtistCsv(writeCsv(row));

        ArgumentCaptor<Artist> captor = ArgumentCaptor.forClass(Artist.class);
        verify(artistRepository).save(captor.capture());
        Artist saved = captor.getValue();
        assertThat(saved.getIsGroup()).isTrue();
        assertThat(saved.getItunesId()).isEqualTo("4691436");
        assertThat(saved.getGeneration()).isEqualTo("1세대");
        assertThat(saved.getDebutYear()).isEqualTo(1996);
        assertThat(saved.getAgency()).isEqualTo("SM엔터테인먼트");
        assertThat(saved.getGenres()).isEqualTo("K-Pop, Dance");
        assertThat(saved.getDescription()).isEqualTo("아티스트소개");
        assertThat(saved.getFandomCulture()).isEqualTo("팬덤문화");
        assertThat(saved.getTrackTotal()).isEqualTo(80);
        assertThat(result).isEqualTo(new ArtistBulkImportResult(1, 1, 0, 0));
    }

    @Test
    void needs_text가_Y여도_빈_필드는_null로_그대로_적재한다() throws IOException {
        // needs_text 는 CSV 전용 진행상태 표시일 뿐 DB 컬럼이 아니라서, 값과 무관하게 적재한다
        when(artistRepository.existsByExternalArtistId("A0162")).thenReturn(false);
        when(contentRepository.save(any(Content.class))).thenReturn(mock(Content.class));
        when(artistRepository.save(any(Artist.class))).thenAnswer(inv -> inv.getArgument(0));

        String row = "A0162,젝스키스,,,,그룹,,,,,,,,,Y\n";
        ArtistBulkImportResult result = service.importAllArtistCsv(writeCsv(row));

        ArgumentCaptor<Artist> captor = ArgumentCaptor.forClass(Artist.class);
        verify(artistRepository).save(captor.capture());
        assertThat(captor.getValue().getIsGroup()).isTrue();
        assertThat(captor.getValue().getDescription()).isNull();
        assertThat(result).isEqualTo(new ArtistBulkImportResult(1, 1, 0, 0));
    }

    @Test
    void 이미_있는_아티스트는_건너뛴다() throws IOException {
        when(artistRepository.existsByExternalArtistId("A0001")).thenReturn(true);

        String row = "A0001,H.O.T,,,,,,,,,,,,,N\n";
        ArtistBulkImportResult result = service.importAllArtistCsv(writeCsv(row));

        verify(artistRepository, never()).save(any());
        assertThat(result).isEqualTo(new ArtistBulkImportResult(1, 0, 1, 0));
    }

    private Path writeCsv(String rows) throws IOException {
        Path csv = tempDir.resolve("artist.csv");
        Files.writeString(csv, HEADER + rows, StandardCharsets.UTF_8);
        return csv;
    }
}
