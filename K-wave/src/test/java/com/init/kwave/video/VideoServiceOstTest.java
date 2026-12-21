package com.init.kwave.video;

import com.init.kwave.filming.service.FilmingLocationService;
import com.init.kwave.foodscene.service.FoodSceneService;

import com.init.kwave.video.service.CharacterNameLoader;
import com.init.kwave.video.service.DirectorNameLoader;
import com.init.kwave.video.service.ActorNameLoader;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.song.entity.Song;
import com.init.kwave.video.dto.OstResponse;
import com.init.kwave.video.dto.OttLinkResponse;
import com.init.kwave.video.dto.TrailerResponse;
import com.init.kwave.video.dto.VideoResponse;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.entity.VideoOttLink;
import com.init.kwave.video.entity.VideoTrailer;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.FamousLineRepository;
import com.init.kwave.video.repository.FamousLineTranslationRepository;
import com.init.kwave.video.repository.GenreRepository;
import com.init.kwave.video.repository.VideoActorRepository;
import com.init.kwave.video.repository.VideoCulturalBackgroundRepository;
import com.init.kwave.video.repository.VideoGenreRepository;
import com.init.kwave.video.repository.VideoOstRepository;
import com.init.kwave.video.repository.VideoOttLinkRepository;
import com.init.kwave.video.repository.VideoTrailerRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.GenreService;
import com.init.kwave.video.service.RelatedVideoService;
import com.init.kwave.video.service.SeasonInfoParser;
import com.init.kwave.video.service.VideoBatchLoader;
import com.init.kwave.video.service.VideoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VideoServiceOstTest {

    private static final int VIDEO_ID = 7;
    private static final int ARTIST_CONTENT_ID = 80;

    @Mock
    private VideoRepository videoRepository;

    @Mock
    private VideoOstRepository videoOstRepository;

    @Mock
    private SeasonInfoParser seasonInfoParser;
    @Mock
    private VideoBatchLoader videoBatchLoader;
    @Mock
    private RelatedVideoService relatedVideoService;
    @Mock
    private GenreService genreService;

    // getVideo 가 사용하는 나머지 의존성은 빈 결과를 돌려주는 기본 목으로 둔다
    @Mock
    private ActorRepository actorRepository;
    @Mock
    private FamousLineRepository famousLineRepository;
    @Mock
    private FamousLineTranslationRepository famousLineTranslationRepository;
    @Mock
    private VideoOttLinkRepository videoOttLinkRepository;
    @Mock
    private VideoTrailerRepository videoTrailerRepository;
    @Mock
    private GenreRepository genreRepository;
    @Mock
    private VideoGenreRepository videoGenreRepository;
    @Mock
    private VideoActorRepository videoActorRepository;
    @Mock
    private ContentTranslationRepository contentTranslationRepository;
    @Mock
    private ContentRelationRepository contentRelationRepository;
    @Mock
    private VideoCulturalBackgroundRepository culturalBackgroundRepository;

    @Mock

    private ActorNameLoader actorNameLoader;


    @Mock


    private DirectorNameLoader directorNameLoader;



    @Mock


    private CharacterNameLoader characterNameLoader;



    @Mock
    private FoodSceneService foodSceneService;

    @Mock
    private FilmingLocationService filmingLocationService;

    @InjectMocks
    private VideoService videoService;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(relatedVideoService.getRelated(
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(org.springframework.data.domain.Page.empty());
        Video video = mock(Video.class);
        Content content = mock(Content.class);
        Subcategory subcategory = mock(Subcategory.class);
        when(video.getContentId()).thenReturn(VIDEO_ID);
        when(video.getContent()).thenReturn(content);
        when(content.getSubcategory()).thenReturn(subcategory);
        when(subcategory.getCode()).thenReturn("DRAMA");
        when(videoRepository.findById(VIDEO_ID)).thenReturn(Optional.of(video));
    }

    @Test
    void 영상에_연결된_OST를_곡_정보와_함께_돌려준다() {
        Song song = song(1, 70, "지금 만나러 갈게", 5, "god", LocalDate.of(2020, 9, 7));
        when(videoOstRepository.findOstsByVideoContentId(eq(VIDEO_ID), any(Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(song)));

        VideoResponse response = videoService.getVideo(VIDEO_ID, "ko");

        assertThat(response.osts()).containsExactly(
                new OstResponse(1, 70, "지금 만나러 갈게", 5, "god", "img.jpg", LocalDate.of(2020, 9, 7)));
    }

    @Test
    void OST_곡_제목과_가수_이름은_요청_언어_번역으로_돌려준다() {
        Song song = song(1, 70, "지금 만나러 갈게", 5, "god", LocalDate.of(2020, 9, 7));
        when(videoOstRepository.findOstsByVideoContentId(eq(VIDEO_ID), any(Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(song)));
        when(videoBatchLoader.translations(List.of(70, ARTIST_CONTENT_ID), "en")).thenReturn(Map.of(
                70, ContentTranslation.builder().contentId(70).language("en").title("I'll Go to You").build(),
                ARTIST_CONTENT_ID, ContentTranslation.builder().contentId(ARTIST_CONTENT_ID).language("en").title("g.o.d").build()));

        VideoResponse response = videoService.getVideo(VIDEO_ID, "en");

        assertThat(response.osts()).containsExactly(
                new OstResponse(1, 70, "I'll Go to You", 5, "g.o.d", "img.jpg", LocalDate.of(2020, 9, 7)));
    }

    @Test
    void OST가_없으면_빈_목록을_돌려준다() {
        when(videoOstRepository.findOstsByVideoContentId(eq(VIDEO_ID), any(Pageable.class)))
                .thenReturn(org.springframework.data.domain.Page.empty());

        VideoResponse response = videoService.getVideo(VIDEO_ID, "ko");

        assertThat(response.osts()).isEmpty();
    }

    @Test
    void 상세에_OTT_바로가기를_OTT_이름_순으로_담는다() {
        when(videoOstRepository.findOstsByVideoContentId(eq(VIDEO_ID), any(Pageable.class)))
                .thenReturn(org.springframework.data.domain.Page.empty());
        when(videoOttLinkRepository.findByContentIdOrderByProvider(VIDEO_ID)).thenReturn(List.of(
                new VideoOttLink(VIDEO_ID, "disney", "https://www.disneyplus.com/movies/wd/yubu"),
                new VideoOttLink(VIDEO_ID, "netflix", "https://www.netflix.com/title/81221938")));

        VideoResponse response = videoService.getVideo(VIDEO_ID, "ko");

        assertThat(response.ottLinks()).containsExactly(
                new OttLinkResponse("disney", "https://www.disneyplus.com/movies/wd/yubu"),
                new OttLinkResponse("netflix", "https://www.netflix.com/title/81221938"));
    }

    @Test
    void OTT_바로가기가_없으면_빈_목록을_담는다() {
        when(videoOstRepository.findOstsByVideoContentId(eq(VIDEO_ID), any(Pageable.class)))
                .thenReturn(org.springframework.data.domain.Page.empty());

        VideoResponse response = videoService.getVideo(VIDEO_ID, "ko");

        assertThat(response.ottLinks()).isEmpty();
    }

    @Test
    void 상세에_유튜브_예고편을_담는다() {
        when(videoOstRepository.findOstsByVideoContentId(eq(VIDEO_ID), any(Pageable.class)))
                .thenReturn(org.springframework.data.domain.Page.empty());
        when(videoTrailerRepository.findById(VIDEO_ID)).thenReturn(java.util.Optional.of(
                new VideoTrailer(VIDEO_ID, "ls6_sLGtcwM", "Trailer", "en", "Official Trailer")));

        VideoResponse response = videoService.getVideo(VIDEO_ID, "ko");

        assertThat(response.trailer()).isEqualTo(new TrailerResponse("ls6_sLGtcwM", "Trailer", "en", "Official Trailer"));
    }

    @Test
    void 예고편이_없으면_null_을_담는다() {
        when(videoOstRepository.findOstsByVideoContentId(eq(VIDEO_ID), any(Pageable.class)))
                .thenReturn(org.springframework.data.domain.Page.empty());

        VideoResponse response = videoService.getVideo(VIDEO_ID, "ko");

        assertThat(response.trailer()).isNull();
    }

    @Test
    void OST는_최대_50곡까지만_요청한다() {
        when(videoOstRepository.findOstsByVideoContentId(eq(VIDEO_ID), any(Pageable.class)))
                .thenReturn(org.springframework.data.domain.Page.empty());

        videoService.getVideo(VIDEO_ID, "ko");

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(videoOstRepository).findOstsByVideoContentId(eq(VIDEO_ID), captor.capture());
        assertThat(captor.getValue().getPageNumber()).isZero();
        assertThat(captor.getValue().getPageSize()).isEqualTo(50);
    }

    private Song song(int songId, int contentId, String title, int artistId, String artistName, LocalDate releaseDate) {
        Content songContent = mock(Content.class);
        when(songContent.getContentId()).thenReturn(contentId);
        Content artistContent = mock(Content.class);
        when(artistContent.getContentId()).thenReturn(ARTIST_CONTENT_ID);
        Artist artist = mock(Artist.class);
        when(artist.getContent()).thenReturn(artistContent);
        when(artist.getArtistId()).thenReturn(artistId);
        when(artist.getName()).thenReturn(artistName);
        Song song = mock(Song.class);
        when(song.getSongId()).thenReturn(songId);
        when(song.getContent()).thenReturn(songContent);
        when(song.getTitle()).thenReturn(title);
        when(song.getArtist()).thenReturn(artist);
        when(song.getAlbumImgUrl()).thenReturn("img.jpg");
        when(song.getReleaseDate()).thenReturn(releaseDate);
        return song;
    }
}
