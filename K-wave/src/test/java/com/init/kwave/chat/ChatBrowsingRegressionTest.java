package com.init.kwave.chat;

import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.chat.service.CatalogChatService;
import com.init.kwave.search.service.SearchService;
import com.init.kwave.song.service.SongService;
import com.init.kwave.video.dto.VideoSummaryResponse;
import com.init.kwave.video.service.VideoService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;

class ChatBrowsingRegressionTest {
    @Test void watchStarterFetchesPopularVideosInsteadOfSearchingTheSentence() {
        var search=mock(SearchService.class); var videos=mock(VideoService.class);
        var artists=mock(ArtistService.class); var songs=mock(SongService.class);
        var video=mock(VideoSummaryResponse.class);
        when(video.contentId()).thenReturn(1); when(video.type()).thenReturn("MOVIE"); when(video.title()).thenReturn("Parasite");
        when(videos.getVideos(any(),eq("en"),any())).thenReturn(new PageImpl<>(List.of(video)));
        var result=new CatalogChatService(search,videos,artists,songs).answer("What should I watch first?","en",null,List.of());
        assertThat(result.response().suggestions()).extracting(c->c.title()).containsExactly("Parasite");
        verifyNoInteractions(search);
    }
    @Test void groupsStarterReturnsGroupsAndExcludesSoloArtists() {
        var search=mock(SearchService.class); var videos=mock(VideoService.class);
        var artists=mock(ArtistService.class); var songs=mock(SongService.class);
        var group=mock(ArtistResponse.class); var solo=mock(ArtistResponse.class);
        when(group.isGroup()).thenReturn(true); when(group.artistId()).thenReturn(2); when(group.contentId()).thenReturn(200); when(group.name()).thenReturn("BTS");
        when(solo.isGroup()).thenReturn(false);
        when(artists.getArtists(any(),isNull(),isNull(),eq("en"))).thenReturn(new PageImpl<>(List.of(solo,group)));
        var result=new CatalogChatService(search,videos,artists,songs).answer("Show me K-POP groups","en",null,List.of());
        assertThat(result.response().suggestions()).extracting(c->c.title()).containsExactly("BTS");
        verifyNoInteractions(search);
    }
}

