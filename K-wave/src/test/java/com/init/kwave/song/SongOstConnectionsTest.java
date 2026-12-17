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

    @Test
    void OST가_아닌_곡도_가수의_OST는_돌려주고_작품은_비운다() {
        when(songOstRepository.findOstVideos(SONG_CONTENT_ID)).thenReturn(List.of());
        when(songOstRepository.findArtistOsts(eq(ARTIST_ID), eq(SONG_ID), any(Pageable.class))).thenReturn(List.of(
                new ArtistOstRow(2, 71, "OST 곡", null, 200, "DRAMA", "드라마", null, null)));

        SongOstConnectionsResponse result = songService.getOstConnections(SONG_ID, "en");

        assertThat(result.ostOf()).isEmpty();
        assertThat(result.artistOsts()).hasSize(1);
        assertThat(result.artistOsts().get(0).video().year()).isNull();
    }

    @Test
    void 가수의_OST가_이_곡뿐이면_다른_OST는_비어_있다() {
        when(songOstRepository.findOstVideos(SONG_CONTENT_ID)).thenReturn(List.of(
                new OstVideoRow(100, "DRAMA", "드라마", null, null)));
        when(songOstRepository.findArtistOsts(eq(ARTIST_ID), eq(SONG_ID), any(Pageable.class))).thenReturn(List.of());

        SongOstConnectionsResponse result = songService.getOstConnections(SONG_ID, "en");

        assertThat(result.ostOf()).hasSize(1);
        assertThat(result.artistOsts()).isEmpty();
    }

    @Test
    void 번역이_있으면_곡과_작품_제목을_요청_언어로_없으면_원문으로() {
        when(songOstRepository.findOstVideos(SONG_CONTENT_ID)).thenReturn(List.of(
                new OstVideoRow(100, "DRAMA", "태양의 후예", null, null),
                new OstVideoRow(101, "DRAMA", "번역 없는 드라마", null, null)));
        when(songOstRepository.findArtistOsts(eq(ARTIST_ID), eq(SONG_ID), any(Pageable.class))).thenReturn(List.of(
                new ArtistOstRow(2, 71, "말해! 뭐해?", null, 100, "DRAMA", "태양의 후예", null, null)));
        when(translatedTitleLoader.titles(anyCollection(), eq("en")))
                .thenReturn(Map.of(100, "Descendants of the Sun", 71, "Talk Love"));

        SongOstConnectionsResponse result = songService.getOstConnections(SONG_ID, "en");

        assertThat(result.ostOf()).extracting("title").containsExactly("Descendants of the Sun", "번역 없는 드라마");
        assertThat(result.artistOsts().get(0).title()).isEqualTo("Talk Love");
        assertThat(result.artistOsts().get(0).video().title()).isEqualTo("Descendants of the Sun");
    }

    @Test
    void 같은_가수의_OST는_최대_30개까지만_요청한다() {
        when(songOstRepository.findOstVideos(SONG_CONTENT_ID)).thenReturn(List.of());
        when(songOstRepository.findArtistOsts(eq(ARTIST_ID), eq(SONG_ID), any(Pageable.class))).thenReturn(List.of());

        songService.getOstConnections(SONG_ID, "en");

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(songOstRepository).findArtistOsts(eq(ARTIST_ID), eq(SONG_ID), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(30);
        assertThat(captor.getValue().getPageNumber()).isZero();
    }

    @Test
    void 가수가_없는_곡은_가수_OST를_찾지_않는다() {
        when(song.getArtist()).thenReturn(null);
        when(songOstRepository.findOstVideos(SONG_CONTENT_ID)).thenReturn(List.of());

        SongOstConnectionsResponse result = songService.getOstConnections(SONG_ID, "en");

        assertThat(result.artistOsts()).isEmpty();
        verify(songOstRepository, never()).findArtistOsts(any(), any(), any());
    }

    @Test
    void 없는_곡이면_EntityNotFoundException() {
        when(songRepository.findById(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> songService.getOstConnections(999, "en"))
                .isInstanceOf(EntityNotFoundException.class);
    }
}
