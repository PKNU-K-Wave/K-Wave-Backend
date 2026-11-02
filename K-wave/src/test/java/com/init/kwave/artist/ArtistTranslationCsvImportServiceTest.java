package com.init.kwave.artist;

import com.init.kwave.artist.dto.ArtistTranslationImportResult;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.entity.ArtistTranslation;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.artist.repository.ArtistTranslationRepository;
import com.init.kwave.artist.service.ArtistTranslationCsvImportService;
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
class ArtistTranslationCsvImportServiceTest {

    private static final String HEADER = "artist_id,language,description,fandom_name,fandom_culture,source\n";

    @Mock
    private ArtistRepository artistRepository;

    @Mock
    private ArtistTranslationRepository artistTranslationRepository;

    @InjectMocks
    private ArtistTranslationCsvImportService service;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        Artist artist = mock(Artist.class);
        when(artist.getExternalArtistId()).thenReturn("A0022");
        when(artist.getArtistId()).thenReturn(5);
        when(artistRepository.findAll()).thenReturn(List.of(artist));
    }

    @Test
    void 번역이_없으면_새로_넣는다() throws IOException {
        when(artistTranslationRepository.findByArtistIdAndLanguage(5, "en")).thenReturn(Optional.empty());
        Path csv = writeCsv("A0022,en,BTS is a seven-member boy group.,ARMY,ARMY is the fandom of BTS.,machine\n");

        ArtistTranslationImportResult result = service.importTranslationCsv(csv);

        ArgumentCaptor<ArtistTranslation> captor = ArgumentCaptor.forClass(ArtistTranslation.class);
        verify(artistTranslationRepository).save(captor.capture());
        assertThat(captor.getValue().getArtistId()).isEqualTo(5);
        assertThat(captor.getValue().getLanguage()).isEqualTo("en");
        assertThat(captor.getValue().getDescription()).isEqualTo("BTS is a seven-member boy group.");
        assertThat(captor.getValue().getFandomName()).isEqualTo("ARMY");
        assertThat(captor.getValue().getFandomCulture()).isEqualTo("ARMY is the fandom of BTS.");
        assertThat(result).isEqualTo(new ArtistTranslationImportResult(1, 1, 0, 0, 0, 0));
    }

    @Test
    void 이미_있는_번역은_새_값으로_바꾼다() throws IOException {
        ArtistTranslation old = ArtistTranslation.builder()
                .artistId(5).language("ja").description("古い紹介").fandomName("ARMY").fandomCulture("古い説明").build();
        when(artistTranslationRepository.findByArtistIdAndLanguage(5, "ja")).thenReturn(Optional.of(old));
        Path csv = writeCsv("A0022,ja,新しい紹介,ARMY,新しい説明,machine\n");

        ArtistTranslationImportResult result = service.importTranslationCsv(csv);

        verify(artistTranslationRepository, never()).save(any());
        assertThat(old.getDescription()).isEqualTo("新しい紹介");
        assertThat(old.getFandomCulture()).isEqualTo("新しい説明");
        assertThat(result).isEqualTo(new ArtistTranslationImportResult(1, 0, 1, 0, 0, 0));
    }

    @Test
    void 공식_팬덤명이_없으면_팬덤명만_비워_저장한다() throws IOException {
        when(artistTranslationRepository.findByArtistIdAndLanguage(5, "zh")).thenReturn(Optional.empty());
        Path csv = writeCsv("A0022,zh,介绍,,粉丝文化,machine\n");

        service.importTranslationCsv(csv);

        ArgumentCaptor<ArtistTranslation> captor = ArgumentCaptor.forClass(ArtistTranslation.class);
        verify(artistTranslationRepository).save(captor.capture());
        assertThat(captor.getValue().getFandomName()).isNull();
        assertThat(captor.getValue().getDescription()).isEqualTo("介绍");
    }

    @Test
    void 한국어_모르는_언어_빈_번역_없는_아티스트는_건너뛴다() throws IOException {
        Path csv = writeCsv("""
                A0022,ko,소개,아미,팬덤,machine
                A0022,fr,Intro,ARMY,Fandom,machine
                A0022,en,,,,machine
                A9999,en,Intro,FANS,Fandom,machine
                """);

        ArtistTranslationImportResult result = service.importTranslationCsv(csv);

        verify(artistTranslationRepository, never()).save(any());
        assertThat(result).isEqualTo(new ArtistTranslationImportResult(4, 0, 0, 2, 1, 1));
    }

    private Path writeCsv(String rows) throws IOException {
        Path csv = tempDir.resolve("k_artist_translation.csv");
        Files.writeString(csv, "﻿" + HEADER + rows, StandardCharsets.UTF_8);
        return csv;
    }
}
