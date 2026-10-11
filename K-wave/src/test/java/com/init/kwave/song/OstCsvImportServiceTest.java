package com.init.kwave.song;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.SubcategoryRepository;
import com.init.kwave.song.dto.OstImportResult;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.song.service.OstCsvImportService;
import com.init.kwave.video.repository.VideoRepository;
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

@ExtendWith(MockitoExtension.class)
class OstCsvImportServiceTest {

    private static final String HEADER =
            "music_id,video_id,work_title,artist_id,artist_name,itunes_track_id,title,title_en,album_name,release_date,track_time,genre,album_image,preview_url\n";

    @Mock
    private SongRepository songRepository;
    @Mock
    private ArtistRepository artistRepository;
    @Mock
    private ContentRepository contentRepository;
    @Mock
    private ContentRelationRepository contentRelationRepository;
    @Mock
    private SubcategoryRepository subcategoryRepository;
    @Mock
    private VideoRepository videoRepository;

    @InjectMocks
    private OstCsvImportService service;

    @TempDir
    Path tempDir;

    private Artist artist;

    @BeforeEach
    void setUp() {
        when(subcategoryRepository.findByCode("SONG")).thenReturn(Optional.of(mock(Subcategory.class)));
        artist = mock(Artist.class);
        when(artist.getExternalArtistId()).thenReturn("A1");
        when(artistRepository.findAll()).thenReturn(List.of(artist));
    }

    @Test
    void 새_곡은_저장하고_영상과_OST_OF로_연결한다() throws IOException {
        givenVideo(100L, 7);
        Content songContent = givenSavedSongContent(70);
        when(songRepository.findByExternalMusicId("M1")).thenReturn(Optional.empty());
        when(songRepository.save(any(Song.class))).thenAnswer(inv -> inv.getArgument(0));

        OstImportResult result = service.importOstCsv(writeCsv("M1,100,드라마,A1,가수,,노래,,,2020-09-07,,,img.jpg,\n"));

        ArgumentCaptor<ContentRelation> captor = ArgumentCaptor.forClass(ContentRelation.class);
        verify(contentRelationRepository).save(captor.capture());
        assertThat(captor.getValue().getSourceContentId()).isEqualTo(7);
        assertThat(captor.getValue().getTargetContentId()).isEqualTo(songContent.getContentId());
        assertThat(captor.getValue().getRelationType()).isEqualTo("OST_OF");
        assertThat(result).isEqualTo(new OstImportResult(1, 1, 1, 0, 0, 0, 0));
    }

    @Test
    void 이미_있는_곡은_새로_만들지_않고_관계만_보강한다() throws IOException {
        givenVideo(100L, 7);
        Song existing = mock(Song.class);
        Content existingContent = mock(Content.class);
        when(existingContent.getContentId()).thenReturn(70);
        when(existing.getContent()).thenReturn(existingContent);
        when(songRepository.findByExternalMusicId("M1")).thenReturn(Optional.of(existing));

        OstImportResult result = service.importOstCsv(writeCsv("M1,100,드라마,A1,가수,,노래,,,,,,,\n"));

        verify(songRepository, never()).save(any());
        verify(contentRelationRepository).save(any(ContentRelation.class));
        assertThat(result).isEqualTo(new OstImportResult(1, 0, 1, 1, 0, 0, 0));
    }

    @Test
    void 이미_있는_관계는_다시_만들지_않는다() throws IOException {
        givenVideo(100L, 7);
        Song existing = mock(Song.class);
        Content existingContent = mock(Content.class);
        when(existingContent.getContentId()).thenReturn(70);
        when(existing.getContent()).thenReturn(existingContent);
        when(songRepository.findByExternalMusicId("M1")).thenReturn(Optional.of(existing));
        ContentRelation relation = ContentRelation.builder()
                .sourceContentId(7).targetContentId(70).relationType("OST_OF").build();
        when(contentRelationRepository.findByRelationType("OST_OF")).thenReturn(List.of(relation));

        OstImportResult result = service.importOstCsv(writeCsv("M1,100,드라마,A1,가수,,노래,,,,,,,\n"));

        verify(contentRelationRepository, never()).save(any());
        assertThat(result.relationsCreated()).isZero();
    }

    @Test
    void 영상이_없으면_건너뛴다() throws IOException {
        when(contentRepository.findByTmdbId(999L)).thenReturn(Optional.empty());

        OstImportResult result = service.importOstCsv(writeCsv("M1,999,없는작품,A1,가수,,노래,,,,,,,\n"));

        verify(songRepository, never()).save(any());
        assertThat(result).isEqualTo(new OstImportResult(1, 0, 0, 0, 1, 0, 0));
    }

    @Test
    void 아티스트가_없으면_건너뛴다() throws IOException {
        givenVideo(100L, 7);
        when(songRepository.findByExternalMusicId("M1")).thenReturn(Optional.empty());

        OstImportResult result = service.importOstCsv(writeCsv("M1,100,드라마,모르는가수,가수,,노래,,,,,,,\n"));

        verify(songRepository, never()).save(any());
        assertThat(result).isEqualTo(new OstImportResult(1, 0, 0, 0, 0, 1, 0));
    }

    @Test
    void 곡_ID나_제목이_비어_있으면_건너뛴다() throws IOException {
        OstImportResult result = service.importOstCsv(writeCsv(",100,드라마,A1,가수,,노래,,,,,,,\nM2,100,드라마,A1,가수,, ,,,,,,,\n"));

        verify(songRepository, never()).save(any());
        assertThat(result).isEqualTo(new OstImportResult(2, 0, 0, 0, 0, 0, 2));
    }

    private void givenVideo(Long tmdbId, Integer contentId) {
        Content content = mock(Content.class);
        when(content.getContentId()).thenReturn(contentId);
        when(contentRepository.findByTmdbId(tmdbId)).thenReturn(Optional.of(content));
        when(videoRepository.existsById(contentId)).thenReturn(true);
    }

    private Content givenSavedSongContent(Integer contentId) {
        Content songContent = mock(Content.class);
        when(songContent.getContentId()).thenReturn(contentId);
        when(contentRepository.save(any(Content.class))).thenReturn(songContent);
        return songContent;
    }

    private Path writeCsv(String rows) throws IOException {
        Path csv = tempDir.resolve("ost.csv");
        Files.writeString(csv, HEADER + rows, StandardCharsets.UTF_8);
        return csv;
    }
}
