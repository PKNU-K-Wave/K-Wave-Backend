package com.init.kwave.song;

import com.init.kwave.song.dto.SongGenreImportResult;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.song.service.SongGenreCsvImportService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SongGenreCsvImportServiceTest {

    private static final String HEADER = "music_id,genre_main,genre_sub,genre_scores,mood_main,mood_scores\n";

    @Mock
    private SongRepository songRepository;

    @InjectMocks
    private SongGenreCsvImportService service;

    @TempDir
    Path tempDir;

    @Test
    void 곡에_장르와_분위기를_채운다() throws IOException {
        Song song = song("M00002");
        when(songRepository.findAll()).thenReturn(List.of(song));
        Path csv = writeCsv("M00002,Dance,Euro House,"
                + "\"{\"\"Dance\"\": 0.73, \"\"Ballad\"\": 0.03}\",happy,"
                + "\"{\"\"happy\"\": 0.97, \"\"sad\"\": 0.01}\"\n");

        SongGenreImportResult result = service.importGenreCsv(csv);

        assertThat(song.getGenreMain()).isEqualTo("Dance");
        assertThat(song.getGenreSub()).isEqualTo("Euro House");
        assertThat(song.getGenreScores()).containsEntry("Dance", 0.73).containsEntry("Ballad", 0.03);
        assertThat(song.getMoodMain()).isEqualTo("happy");
        assertThat(song.getMoodScores()).containsEntry("happy", 0.97).containsEntry("sad", 0.01);
        assertThat(result).isEqualTo(new SongGenreImportResult(1, 1, 0));
    }

    @Test
    void 곡이_없는_행은_건너뛴다() throws IOException {
        when(songRepository.findAll()).thenReturn(List.of());
        Path csv = writeCsv("M99999,Dance,Euro House,,happy,\n");

        SongGenreImportResult result = service.importGenreCsv(csv);

        assertThat(result).isEqualTo(new SongGenreImportResult(1, 0, 1));
    }

    @Test
    void 점수_JSON이_비었거나_깨졌으면_점수만_비운다() throws IOException {
        Song song = song("M00002");
        when(songRepository.findAll()).thenReturn(List.of(song));
        Path csv = writeCsv("M00002,Ballad,Korean Ballad,,sad,not-json\n");

        SongGenreImportResult result = service.importGenreCsv(csv);

        assertThat(song.getGenreMain()).isEqualTo("Ballad");
        assertThat(song.getMoodMain()).isEqualTo("sad");
        assertThat(song.getGenreScores()).isNull();
        assertThat(song.getMoodScores()).isNull();
        assertThat(result).isEqualTo(new SongGenreImportResult(1, 1, 0));
    }

    @Test
    void 다시_적재하면_새_값으로_덮어쓴다() throws IOException {
        Song song = song("M00002");
        song.updateGenreMood("Rock", "Hard Rock", null, "intense", null);
        when(songRepository.findAll()).thenReturn(List.of(song));
        Path csv = writeCsv("M00002,Dance,Euro House,,happy,\n");

        service.importGenreCsv(csv);

        assertThat(song.getGenreMain()).isEqualTo("Dance");
        assertThat(song.getGenreSub()).isEqualTo("Euro House");
        assertThat(song.getMoodMain()).isEqualTo("happy");
    }

    private static Song song(String musicId) {
        return Song.builder()
                .title("Candy")
                .externalMusicId(musicId)
                .build();
    }

    private Path writeCsv(String rows) throws IOException {
        Path csv = tempDir.resolve("k_music_genre.csv");
        Files.writeString(csv, HEADER + rows, StandardCharsets.UTF_8);
        return csv;
    }
}
