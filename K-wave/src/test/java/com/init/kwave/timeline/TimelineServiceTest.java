package com.init.kwave.timeline;

import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.service.SongService;
import com.init.kwave.timeline.dto.YearCountResponse;
import com.init.kwave.timeline.dto.YearResponse;
import com.init.kwave.timeline.service.TimelineService;
import com.init.kwave.video.dto.VideoSummaryResponse;
import com.init.kwave.video.service.VideoService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TimelineServiceTest {

    private final SongService songService = mock(SongService.class);
    private final VideoService videoService = mock(VideoService.class);
    private final ArtistService artistService = mock(ArtistService.class);
    private final TimelineService timelineService = new TimelineService(songService, videoService, artistService);

    @Test
    void 그해_곡_영상_데뷔_아티스트를_묶고_개수는_전체_개수를_쓴다() {
        SongResponse song = mock(SongResponse.class);
        VideoSummaryResponse video = mock(VideoSummaryResponse.class);
        ArtistResponse artist = mock(ArtistResponse.class);
        Page<SongResponse> songs = new PageImpl<>(List.of(song), PageRequest.of(0, 1), 767);
        Page<VideoSummaryResponse> videos = new PageImpl<>(List.of(video), PageRequest.of(0, 1), 101);
        when(songService.getPopularSongsOfYear(2016, 1, "en")).thenReturn(songs);
        when(videoService.getPopularVideosOfYear(2016, 1, "en")).thenReturn(videos);
        when(artistService.getDebutArtists(2016, 1, "en")).thenReturn(List.of(artist));

        YearResponse response = timelineService.getYear(2016, 1, "en");

        assertThat(response.year()).isEqualTo(2016);
        assertThat(response.songCount()).isEqualTo(767);
        assertThat(response.videoCount()).isEqualTo(101);
        assertThat(response.songs()).containsExactly(song);
        assertThat(response.videos()).containsExactly(video);
        assertThat(response.debutArtists()).containsExactly(artist);
    }

    @Test
    void 데이터가_없는_연도는_빈_목록과_0개() {
        when(songService.getPopularSongsOfYear(1950, 10, "en")).thenReturn(Page.empty());
        when(videoService.getPopularVideosOfYear(1950, 10, "en")).thenReturn(Page.empty());
        when(artistService.getDebutArtists(1950, 10, "en")).thenReturn(List.of());

        YearResponse response = timelineService.getYear(1950, 10, "en");

        assertThat(response.songCount()).isZero();
        assertThat(response.videoCount()).isZero();
        assertThat(response.songs()).isEmpty();
        assertThat(response.videos()).isEmpty();
        assertThat(response.debutArtists()).isEmpty();
    }

    @Test
    void 연도_목록은_곡과_영상_연도를_합쳐_오름차순으로_한쪽만_있으면_0() {
        Map<Integer, Long> songCounts = new LinkedHashMap<>();
        songCounts.put(1983, 1L);
        songCounts.put(2016, 767L);
        Map<Integer, Long> videoCounts = new LinkedHashMap<>();
        videoCounts.put(1960, 1L);
        videoCounts.put(2016, 101L);
        when(songService.countSongsByYear()).thenReturn(songCounts);
        when(videoService.countVideosByYear()).thenReturn(videoCounts);

        assertThat(timelineService.getYears()).containsExactly(
                new YearCountResponse(1960, 0, 1),
                new YearCountResponse(1983, 1, 0),
                new YearCountResponse(2016, 767, 101));
    }
}
