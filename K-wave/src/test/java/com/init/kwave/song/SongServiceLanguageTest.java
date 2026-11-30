package com.init.kwave.song;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.song.service.SongService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
// 공통 원문 값은 번역이 있는 테스트에서는 쓰이지 않으므로 느슨하게 둔다
@MockitoSettings(strictness = Strictness.LENIENT)
class SongServiceLanguageTest {

    private static final int SONG_CONTENT_ID = 70;
    private static final int ARTIST_CONTENT_ID = 80;

    @Mock
    private SongRepository songRepository;

    @Mock
    private TranslatedTitleLoader translatedTitleLoader;

    @InjectMocks
    private SongService songService;

    @BeforeEach
    void setUp() {
        Content songContent = mock(Content.class);
        when(songContent.getContentId()).thenReturn(SONG_CONTENT_ID);
        Content artistContent = mock(Content.class);
        when(artistContent.getContentId()).thenReturn(ARTIST_CONTENT_ID);
        Artist artist = mock(Artist.class);
        when(artist.getContent()).thenReturn(artistContent);
        when(artist.getName()).thenReturn("방탄소년단");
        Song song = mock(Song.class);
        when(song.getContent()).thenReturn(songContent);
        when(song.getArtist()).thenReturn(artist);
        when(song.getTitle()).thenReturn("봄날");
        when(songRepository.findById(1)).thenReturn(Optional.of(song));
    }

    @Test
    void 번역이_있으면_곡_제목과_가수_이름을_요청_언어로_돌려준다() {
        when(translatedTitleLoader.titles(List.of(SONG_CONTENT_ID, ARTIST_CONTENT_ID), "en"))
                .thenReturn(Map.of(SONG_CONTENT_ID, "Spring Day", ARTIST_CONTENT_ID, "BTS"));

        SongResponse response = songService.getSong(1, "en");

        assertThat(response.title()).isEqualTo("Spring Day");
        assertThat(response.artistName()).isEqualTo("BTS");
        assertThat(response.resolvedLanguage()).isEqualTo("en");
    }

    @Test
    void 번역이_없으면_한국어로_대신_보여주고_resolvedLanguage는_ko() {
        when(translatedTitleLoader.titles(List.of(SONG_CONTENT_ID, ARTIST_CONTENT_ID), "ja")).thenReturn(Map.of());

        SongResponse response = songService.getSong(1, "ja");

        assertThat(response.title()).isEqualTo("봄날");
        assertThat(response.artistName()).isEqualTo("방탄소년단");
        assertThat(response.resolvedLanguage()).isEqualTo("ko");
    }

    @Test
    void 곡_제목_번역이_없어도_가수_이름_번역은_따로_쓴다() {
        when(translatedTitleLoader.titles(List.of(SONG_CONTENT_ID, ARTIST_CONTENT_ID), "zh"))
                .thenReturn(Map.of(ARTIST_CONTENT_ID, "BTS"));

        SongResponse response = songService.getSong(1, "zh");

        assertThat(response.title()).isEqualTo("봄날");
        assertThat(response.artistName()).isEqualTo("BTS");
        assertThat(response.resolvedLanguage()).isEqualTo("ko");
    }

    @Test
    void 없는_곡을_조회하면_EntityNotFoundException으로_404가_된다() {
        assertThatThrownBy(() -> songService.getSong(999, "en"))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("존재하지 않는 노래입니다.");
    }
}
