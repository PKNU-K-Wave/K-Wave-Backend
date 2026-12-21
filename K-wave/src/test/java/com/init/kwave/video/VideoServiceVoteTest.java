package com.init.kwave.video;

import com.init.kwave.filming.service.FilmingLocationService;
import com.init.kwave.foodscene.service.FoodSceneService;

import com.init.kwave.video.service.CharacterNameLoader;
import com.init.kwave.video.service.DirectorNameLoader;
import com.init.kwave.video.service.ActorNameLoader;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.video.dto.VideoListFilter;
import com.init.kwave.video.dto.VideoResponse;
import com.init.kwave.video.dto.VideoSummaryResponse;
import com.init.kwave.video.entity.Video;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VideoServiceVoteTest {

    private static final int VIDEO_ID = 7;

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

    // 평점과 무관한 나머지 의존성은 빈 결과를 돌려주는 기본 목으로 둔다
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

    private Video video;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(videoOstRepository.findOstsByVideoContentId(
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(org.springframework.data.domain.Page.empty());
        org.mockito.Mockito.lenient().when(relatedVideoService.getRelated(
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(org.springframework.data.domain.Page.empty());
        video = mock(Video.class);
        Content content = mock(Content.class);
        Subcategory subcategory = mock(Subcategory.class);
        // 정렬만 확인하는 테스트는 영상 내용을 쓰지 않으므로 lenient 로 둔다
        lenient().when(video.getContentId()).thenReturn(VIDEO_ID);
        lenient().when(video.getContent()).thenReturn(content);
        lenient().when(content.getSubcategory()).thenReturn(subcategory);
        lenient().when(subcategory.getCode()).thenReturn("DRAMA");
        lenient().when(video.getVoteAverage()).thenReturn(new BigDecimal("8.825"));
        lenient().when(video.getVoteCount()).thenReturn(151);
    }

    @Test
    void 상세_응답의_감독과_배역은_요청_언어이고_원문도_같이_보낸다() {
        when(videoRepository.findById(VIDEO_ID)).thenReturn(Optional.of(video));
        when(video.getDirector()).thenReturn("황동혁");
        when(video.getDirectorTmdbId()).thenReturn(1234L);
        when(directorNameLoader.names(List.of(1234L), "en")).thenReturn(Map.of(1234L, "Hwang Dong-hyuk"));
        com.init.kwave.video.entity.Actor actor = com.init.kwave.video.entity.Actor.builder()
                .tmdbPersonId(1L).name("이정재").build();
        org.springframework.test.util.ReflectionTestUtils.setField(actor, "actorId", 10);
        when(actorRepository.findAllByContentId(VIDEO_ID)).thenReturn(List.of(actor));
        when(videoActorRepository.findByContentId(VIDEO_ID)).thenReturn(List.of(
                com.init.kwave.video.entity.VideoActor.builder().actorId(10).contentId(VIDEO_ID).characterName("성기훈").castOrder(1).build()));
        when(characterNameLoader.names(org.mockito.ArgumentMatchers.anyCollection(), org.mockito.ArgumentMatchers.eq("en")))
                .thenReturn(Map.of("성기훈", "Seong Gi-hun"));

        VideoResponse response = videoService.getVideo(VIDEO_ID, "en");

        assertThat(response.director()).isEqualTo("Hwang Dong-hyuk");
        assertThat(response.originalDirector()).isEqualTo("황동혁");
        assertThat(response.actors().get(0).characterName()).isEqualTo("Seong Gi-hun");
        assertThat(response.actors().get(0).originalCharacterName()).isEqualTo("성기훈");
    }

    @Test
    void 여러_편을_준_순서대로_목록_응답으로_주고_없는_영상은_뺀다() {
        Video other = mock(Video.class);
        Content content = mock(Content.class);
        Subcategory movie = mock(Subcategory.class);
        when(other.getContentId()).thenReturn(8);
        when(other.getContent()).thenReturn(content);
        when(content.getSubcategory()).thenReturn(movie);
        when(movie.getCode()).thenReturn("MOVIE");
        when(videoRepository.findByContentIdIn(List.of(8, 99, VIDEO_ID))).thenReturn(List.of(video, other));

        List<VideoSummaryResponse> result = videoService.getVideosInOrder(List.of(8, 99, VIDEO_ID), "en");

        assertThat(result).extracting(VideoSummaryResponse::contentId).containsExactly(8, VIDEO_ID);
        assertThat(result).extracting(VideoSummaryResponse::type).containsExactly("MOVIE", "DRAMA");
        assertThat(videoService.getVideosInOrder(List.of(), "en")).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void 같은_감독의_다른_작품은_투표_수_순으로_limit_편까지() {
        when(videoRepository.findById(VIDEO_ID)).thenReturn(Optional.of(video));
        when(video.getDirectorTmdbId()).thenReturn(21684L);
        Video other = mock(Video.class);
        Content content = mock(Content.class);
        Subcategory subcategory = mock(Subcategory.class);
        when(other.getContentId()).thenReturn(551);
        when(other.getContent()).thenReturn(content);
        when(content.getSubcategory()).thenReturn(subcategory);
        when(subcategory.getCode()).thenReturn("MOVIE");
        when(videoRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(other)));

        List<VideoSummaryResponse> works = videoService.getOtherWorksOfDirector(VIDEO_ID, 6, "en");

        assertThat(works).extracting(VideoSummaryResponse::contentId).containsExactly(551);
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(videoRepository).findAll(any(Specification.class), page.capture());
        assertThat(page.getValue().getPageSize()).isEqualTo(6);
        assertThat(page.getValue().getSort().getOrderFor("voteCount").isDescending()).isTrue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void 감독_번호가_없으면_다른_작품은_빈_목록() {
        when(videoRepository.findById(VIDEO_ID)).thenReturn(Optional.of(video));
        when(video.getDirectorTmdbId()).thenReturn(null);

        assertThat(videoService.getOtherWorksOfDirector(VIDEO_ID, 6, "en")).isEmpty();
        org.mockito.Mockito.verify(videoRepository, org.mockito.Mockito.never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void 상세_응답에_평점과_투표수가_들어간다() {
        when(videoRepository.findById(VIDEO_ID)).thenReturn(Optional.of(video));

        VideoResponse response = videoService.getVideo(VIDEO_ID, "ko");

        assertThat(response.voteAverage()).isEqualByComparingTo("8.825");
        assertThat(response.voteCount()).isEqualTo(151);
    }

    @Test
    @SuppressWarnings("unchecked")
    void 목록_응답에_평점과_투표수가_들어간다() {
        Pageable pageable = PageRequest.of(0, 20);
        when(videoRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(video), pageable, 1));

        Page<VideoSummaryResponse> page =
                videoService.getVideos(new VideoListFilter(null, null, null, null, null, null, null), "ko", pageable);

        VideoSummaryResponse item = page.getContent().get(0);
        assertThat(item.voteAverage()).isEqualByComparingTo("8.825");
        assertThat(item.voteCount()).isEqualTo(151);
        assertThat(item.relatedCount()).isZero();
        assertThat(item.relatedContentIds()).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void 평점_내림차순이면_페이지_정렬을_비우고_투표_하한_정렬로_바꾼다() {
        Pageable ratingDesc = PageRequest.of(2, 12, Sort.by(Sort.Direction.DESC, "voteAverage").and(Sort.by("contentId")));
        when(videoRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), ratingDesc, 0));

        videoService.getVideos(new VideoListFilter(null, null, null, null, null, null, null), "ko", ratingDesc);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(videoRepository).findAll(any(Specification.class), captor.capture());
        assertThat(captor.getValue().getSort().isUnsorted()).isTrue();
        assertThat(captor.getValue().getPageNumber()).isEqualTo(2);
        assertThat(captor.getValue().getPageSize()).isEqualTo(12);
    }

    @Test
    @SuppressWarnings("unchecked")
    void 다른_정렬은_요청한_정렬을_그대로_쓴다() {
        Pageable byDate = PageRequest.of(0, 12, Sort.by(Sort.Direction.DESC, "releaseDate"));
        when(videoRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), byDate, 0));

        videoService.getVideos(new VideoListFilter(null, null, null, null, null, null, null), "ko", byDate);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(videoRepository).findAll(any(Specification.class), captor.capture());
        assertThat(captor.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "releaseDate"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void 목록_연관_수는_영상끼리만_세고_OST_는_따로_센다() {
        Pageable pageable = PageRequest.of(0, 20);
        when(videoRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(video), pageable, 1));
        ContentRelation coStar = ContentRelation.builder().sourceContentId(VIDEO_ID).targetContentId(8).relationType("CO_STAR").build();
        ContentRelation coStarReverse = ContentRelation.builder().sourceContentId(9).targetContentId(VIDEO_ID).relationType("CO_STAR").build();
        ContentRelation ost = ContentRelation.builder().sourceContentId(VIDEO_ID).targetContentId(16309).relationType("OST_OF").build();
        when(contentRelationRepository.findAllByContentIdIn(List.of(VIDEO_ID))).thenReturn(List.of(coStar, coStarReverse, ost));

        VideoSummaryResponse item = videoService
                .getVideos(new VideoListFilter(null, null, null, null, null, null, null), "ko", pageable).getContent().get(0);

        assertThat(item.relatedCount()).isEqualTo(2);
        assertThat(item.ostCount()).isEqualTo(1);
        assertThat(item.relatedContentIds()).containsExactlyInAnyOrder(8, 9, 16309);
    }

    @Test
    @SuppressWarnings("unchecked")
    void 작품_속_음식_연결은_연관_영상_수에_세지_않는다() {
        Pageable pageable = PageRequest.of(0, 20);
        when(videoRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(video), pageable, 1));
        ContentRelation coStar = ContentRelation.builder().sourceContentId(VIDEO_ID).targetContentId(8).relationType("CO_STAR").build();
        ContentRelation foodIn = ContentRelation.builder().sourceContentId(VIDEO_ID).targetContentId(2051).relationType("FOOD_IN").build();
        when(contentRelationRepository.findAllByContentIdIn(List.of(VIDEO_ID))).thenReturn(List.of(coStar, foodIn));

        VideoSummaryResponse item = videoService
                .getVideos(new VideoListFilter(null, null, null, null, null, null, null), "ko", pageable).getContent().get(0);

        assertThat(item.relatedCount()).isEqualTo(1);
        assertThat(item.ostCount()).isZero();
    }

    @Test
    @SuppressWarnings("unchecked")
    void 평점_오름차순도_페이지_정렬을_비우고_투표_하한_정렬로_바꾼다() {
        Pageable ratingAsc = PageRequest.of(0, 12, Sort.by(Sort.Direction.ASC, "voteAverage").and(Sort.by("contentId")));
        when(videoRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), ratingAsc, 0));

        videoService.getVideos(new VideoListFilter(null, null, null, null, null, null, null), "ko", ratingAsc);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(videoRepository).findAll(any(Specification.class), captor.capture());
        assertThat(captor.getValue().getSort().isUnsorted()).isTrue();
    }
}
