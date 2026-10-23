package com.init.kwave.song;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.SubcategoryRepository;
import com.init.kwave.song.dto.SongBulkImportResult;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.song.service.SongCsvImportService;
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
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 헤더 기반(CSVReaderHeaderAware) 파싱이라, 실제 서비스가 읽는 컬럼만 있으면 되고 순서는 무관하다.
@ExtendWith(MockitoExtension.class)
class SongCsvImportServiceTest {

    private static final String HEADER =
            "music_id,artist_id,title,album_image,release_date,"
                    + "itunes_track_id,genre,track_time,record_type,track_position,track_count,is_title,preview_url\n";

    @Mock
    private SongRepository songRepository;
    @Mock
    private ArtistRepository artistRepository;
    @Mock
    private ContentRepository contentRepository;
    @Mock
    private SubcategoryRepository subcategoryRepository;

    @InjectMocks
    private SongCsvImportService service;

    @TempDir
    Path tempDir;

    private Artist artist;

    @BeforeEach
    void setUp() {
        when(subcategoryRepository.findByCode("SONG")).thenReturn(Optional.of(mock(Subcategory.class)));
        artist = mock(Artist.class);
        when(artist.getExternalArtistId()).thenReturn("A0001");
        when(artistRepository.findAll()).thenReturn(List.of(artist));
    }

    @Test
    void 새_필드를_포함해서_적재한다() throws IOException {
        when(songRepository.existsByExternalMusicId("M00002")).thenReturn(false);
        when(contentRepository.save(any(Content.class))).thenReturn(mock(Content.class));
        when(songRepository.save(any(Song.class))).thenAnswer(inv -> inv.getArgument(0));

        String row = "M00002,A0001,Candy,img.jpg,1996-09-07,1060455878,K-Pop,3:37,album,1,9,Y,preview.m4a\n";
        SongBulkImportResult result = service.importAllSongCsv(writeCsv(row));

        ArgumentCaptor<Song> captor = ArgumentCaptor.forClass(Song.class);
        verify(songRepository).save(captor.capture());
        Song saved = captor.getValue();
        assertThat(saved.getItunesTrackId()).isEqualTo("1060455878");
        assertThat(saved.getGenre()).isEqualTo("K-Pop");
        assertThat(saved.getTrackSeconds()).isEqualTo(217); // 3분 37초
        assertThat(saved.getRecordType()).isEqualTo("album");
        assertThat(saved.getTrackPosition()).isEqualTo(1);
        assertThat(saved.getTrackCount()).isEqualTo(9);
        assertThat(saved.getIsTitleTrack()).isTrue();
        assertThat(saved.getPreviewUrl()).isEqualTo("preview.m4a");
        assertThat(result).isEqualTo(new SongBulkImportResult(1, 1, 0, 0));
    }

    @Test
    void is_title가_N이면_타이틀곡이_아니다() throws IOException {
        when(songRepository.existsByExternalMusicId("M00003")).thenReturn(false);
        when(contentRepository.save(any(Content.class))).thenReturn(mock(Content.class));
        when(songRepository.save(any(Song.class))).thenAnswer(inv -> inv.getArgument(0));

        String row = "M00003,A0001,널 사랑한 만큼,img.jpg,1996-09-07,,,,,,,N,\n";
        service.importAllSongCsv(writeCsv(row));

        ArgumentCaptor<Song> captor = ArgumentCaptor.forClass(Song.class);
        verify(songRepository).save(captor.capture());
        assertThat(captor.getValue().getIsTitleTrack()).isFalse();
        assertThat(captor.getValue().getTrackSeconds()).isNull();
    }

    @Test
    void 이미_있는_곡은_건너뛴다() throws IOException {
        when(songRepository.existsByExternalMusicId("M00002")).thenReturn(true);

        String row = "M00002,A0001,Candy,img.jpg,1996-09-07,,,,,,,,\n";
        SongBulkImportResult result = service.importAllSongCsv(writeCsv(row));

        verify(songRepository, never()).save(any());
        assertThat(result).isEqualTo(new SongBulkImportResult(1, 0, 1, 0));
    }

    private Path writeCsv(String rows) throws IOException {
        Path csv = tempDir.resolve("song.csv");
        Files.writeString(csv, HEADER + rows, StandardCharsets.UTF_8);
        return csv;
    }
}
