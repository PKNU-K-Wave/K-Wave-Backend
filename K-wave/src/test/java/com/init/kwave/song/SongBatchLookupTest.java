package com.init.kwave.song;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.song.dto.OstVideoResponse;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongOstRepository;
import com.init.kwave.song.repository.SongOstVideoRow;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.song.service.SongService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 챗봇 곡 결과에 쓰는 여러 곡 한 번에 조회 (#165)
class SongBatchLookupTest {

    private final SongRepository songRepository = mock(SongRepository.class);
    private final SongOstRepository songOstRepository = mock(SongOstRepository.class);
    private final TranslatedTitleLoader titles = mock(TranslatedTitleLoader.class);
    private final SongService songService = new SongService(songRepository, titles, songOstRepository);

    @Test
    void 여러_곡의_OST_작품을_곡별로_묶고_제목은_요청_언어로() {
        when(songOstRepository.findOstVideosOfSongs(List.of(70, 80))).thenReturn(List.of(
                new SongOstVideoRow(70, 100, "DRAMA", "태양의 후예", LocalDate.of(2016, 2, 24), null),
                new SongOstVideoRow(70, 101, "MOVIE", "번역 없는 영화", null, null),
                new SongOstVideoRow(80, 102, "DRAMA", "그 해 우리는", LocalDate.of(2021, 12, 6), null)));
        when(titles.titles(anyCollection(), eq("en"))).thenReturn(Map.of(100, "Descendants of the Sun", 102, "Our Beloved Summer"));

        Map<Integer, List<OstVideoResponse>> result = songService.getOstVideosOfSongs(List.of(70, 80, 70), "en");

        assertThat(result.get(70)).extracting(OstVideoResponse::title).containsExactly("Descendants of the Sun", "번역 없는 영화");
        assertThat(result.get(80)).singleElement().satisfies(v -> {
            assertThat(v.contentId()).isEqualTo(102);
            assertThat(v.year()).isEqualTo(2021);
        });
    }

    @Test
    void 곡이_없으면_OST_작품을_조회하지_않는다() {
        assertThat(songService.getOstVideosOfSongs(List.of(), "en")).isEmpty();
        verify(songOstRepository, never()).findOstVideosOfSongs(anyCollection());
    }

    @Test
    void 여러_곡을_준_순서대로_돌려주고_없는_곡은_뺀다() {
        // 목은 stubbing 밖에서 먼저 만든다 (thenReturn 안에서 다른 목을 만들면 Mockito 오류)
        List<Song> found = List.of(song(3, "첫 곡"), song(4, "둘째 곡"));
        when(songRepository.findBySongIdIn(List.of(4, 99, 3))).thenReturn(found);
        when(titles.titles(anyCollection(), eq("en"))).thenReturn(Map.of(1004, "Second song"));

        List<SongResponse> result = songService.getSongsInOrder(List.of(4, 99, 3), "en");

        assertThat(result).extracting(SongResponse::songId).containsExactly(4, 3);
        assertThat(result).extracting(SongResponse::title).containsExactly("Second song", "첫 곡");
        assertThat(songService.getSongsInOrder(List.of(), "en")).isEmpty();
    }

    private static Song song(int songId, String title) {
        Content content = mock(Content.class);
        when(content.getContentId()).thenReturn(1000 + songId);
        Content artistContent = mock(Content.class);
        when(artistContent.getContentId()).thenReturn(2000);
        Artist artist = mock(Artist.class);
        when(artist.getArtistId()).thenReturn(81);
        when(artist.getName()).thenReturn("10cm");
        when(artist.getContent()).thenReturn(artistContent);
        Song song = mock(Song.class);
        when(song.getSongId()).thenReturn(songId);
        when(song.getTitle()).thenReturn(title);
        when(song.getContent()).thenReturn(content);
        when(song.getArtist()).thenReturn(artist);
        return song;
    }
}
