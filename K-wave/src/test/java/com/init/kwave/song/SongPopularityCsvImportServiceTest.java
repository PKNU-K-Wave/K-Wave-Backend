package com.init.kwave.song;

import com.init.kwave.content.dto.PopularityImportResult;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.song.service.SongPopularityCsvImportService;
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
class SongPopularityCsvImportServiceTest {

    private static final String HEADER = "music_id,listeners,lastfm_track\n";

    @Mock
    private SongRepository songRepository;

    @InjectMocks
    private SongPopularityCsvImportService service;

    @TempDir
    Path tempDir;

    @Test
    void CSV의_청취자_수를_곡에_넣는다() throws IOException {
        Song song = song("M00001", null);
        when(songRepository.findAll()).thenReturn(List.of(song));

        PopularityImportResult result = service.importPopularityCsv(writeCsv("M00001,1281938,Super Shy\n"));

        assertThat(song.getLastfmListeners()).isEqualTo(1281938);
        assertThat(result).isEqualTo(new PopularityImportResult(1, 1, 0, 0, 0));
    }

    @Test
    void CSV에_없는_곡은_인기_지표를_비운다() throws IOException {
        Song stale = song("M00002", 500);
        Song empty = song("M00003", null);
        when(songRepository.findAll()).thenReturn(List.of(stale, empty));

        PopularityImportResult result = service.importPopularityCsv(writeCsv(""));

        assertThat(stale.getLastfmListeners()).isNull();
        assertThat(result).isEqualTo(new PopularityImportResult(0, 0, 1, 0, 0));
    }

    @Test
    void 잘못된_행과_없는_곡은_건너뛴다() throws IOException {
        Song song = song("M00001", null);
        when(songRepository.findAll()).thenReturn(List.of(song));

        PopularityImportResult result = service.importPopularityCsv(writeCsv("""
                M00001,-5,x
                ,100,x
                M00001,abc,x
                M99999,100,x
                """));

        assertThat(song.getLastfmListeners()).isNull();
        assertThat(result).isEqualTo(new PopularityImportResult(4, 0, 0, 3, 1));
    }

    private Song song(String musicId, Integer listeners) {
        Song song = Song.builder().externalMusicId(musicId).title("곡").build();
        song.updateLastfmListeners(listeners);
        return song;
    }

    private Path writeCsv(String rows) throws IOException {
        Path csv = tempDir.resolve("k_song_popularity.csv");
        Files.writeString(csv, "﻿" + HEADER + rows, StandardCharsets.UTF_8);
        return csv;
    }
}
