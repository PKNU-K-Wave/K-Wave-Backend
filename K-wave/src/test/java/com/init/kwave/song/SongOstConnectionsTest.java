package com.init.kwave.song;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.song.dto.SongOstConnectionsResponse;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.ArtistOstRow;
import com.init.kwave.song.repository.OstVideoRow;
import com.init.kwave.song.repository.SongOstRepository;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.song.service.SongService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SongOstConnectionsTest {

    private static final int SONG_ID = 1;
    private static final int SONG_CONTENT_ID = 70;
    private static final int ARTIST_ID = 5;

    @Mock
    private SongRepository songRepository;

    @Mock
    private SongOstRepository songOstRepository;

    @Mock
    private TranslatedTitleLoader translatedTitleLoader;

    @InjectMocks
    private SongService songService;

    private Song song;

    @BeforeEach
    void setUp() {
        Content content = mock(Content.class);
        when(content.getContentId()).thenReturn(SONG_CONTENT_ID);
        Artist artist = mock(Artist.class);
        when(artist.getArtistId()).thenReturn(ARTIST_ID);
        song = mock(Song.class);
        when(song.getContent()).thenReturn(content);
        when(song.getArtist()).thenReturn(artist);
        when(songRepository.findById(SONG_ID)).thenReturn(Optional.of(song));
        when(translatedTitleLoader.titles(anyCollection(), eq("en"))).thenReturn(Map.of());
    }

    @Test
    void OST_곡은_나온_작품과_같은_가수의_다른_OST를_돌려준다() {
        when(songOstRepository.findOstVideos(SONG_CONTENT_ID)).thenReturn(List.of(
                new OstVideoRow(100, "DRAMA", "태양의 후예", LocalDate.of(2016, 2, 24), "https://image.tmdb.org/t/p/original/a.jpg")));
        when(songOstRepository.findArtistOsts(eq(ARTIST_ID), eq(SONG_ID), any(Pageable.class))).thenReturn(List.of(
                new ArtistOstRow(2, 71, "다른 곡", "album.jpg", 200, "MOVIE", "다른 영화", LocalDate.of(2013, 1, 1), null)));

        SongOstConnectionsResponse result = songService.getOstConnections(SONG_ID, "en");

        assertThat(result.ostOf()).singleElement().satisfies(video -> {
            assertThat(video.contentId()).isEqualTo(100);
            assertThat(video.type()).isEqualTo("DRAMA");
            assertThat(video.year()).isEqualTo(2016);
            assertThat(video.posterThumbUrl()).isNotNull();
        });
        assertThat(result.artistOsts()).singleElement().satisfies(ost -> {
            assertThat(ost.songId()).isEqualTo(2);
            assertThat(ost.video().contentId()).isEqualTo(200);
            assertThat(ost.video().title()).isEqualTo("다른 영화");
        });
    }
}
