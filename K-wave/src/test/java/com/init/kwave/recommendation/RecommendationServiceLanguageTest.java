package com.init.kwave.recommendation;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.Category;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.recommendation.service.RecommendationService;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRecommendationRow;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.video.dto.RelatedContentResponse;
import com.init.kwave.video.dto.SharedActorResponse;
import com.init.kwave.video.entity.GenreCode;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.GenreCodeRepository;
import com.init.kwave.video.repository.GenreNameCodeRow;
import com.init.kwave.video.repository.VideoRecommendationRow;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.RelatedVideoService;
import com.init.kwave.video.service.VideoBatchLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
// 언어별로 같은 메서드를 다른 인자로 부르므로 느슨하게 둔다
@MockitoSettings(strictness = Strictness.LENIENT)
class RecommendationServiceLanguageTest {

    private static final int VIDEO_ID = 101;

    @Mock
    private VideoRepository videoRepository;
    @Mock
    private SongRepository songRepository;
    @Mock
    private ArtistRepository artistRepository;
    @Mock
    private ContentRelationRepository contentRelationRepository;
    @Mock
    private RelatedVideoService relatedVideoService;
    @Mock
    private VideoBatchLoader videoBatchLoader;
    @Mock
    private GenreCodeRepository genreCodeRepository;
    @Mock
    private TranslatedTitleLoader translatedTitleLoader;

    @InjectMocks
    private RecommendationService recommendationService;

    @BeforeEach
    void setUp() {
        Video video = Video.builder().content(content(VIDEO_ID, "DRAMA")).title("그대에게 드림")
                .releaseDate(LocalDate.of(2026, 7, 13)).build();
        ReflectionTestUtils.setField(video, "contentId", VIDEO_ID);
        when(videoRepository.findAllRecommendationRows()).thenReturn(List.of(row(video)));
        when(videoRepository.findByContentIdIn(anyList())).thenReturn(List.of(video));
        // 원본 장르는 한국어, 공통 장르 코드는 DRAMA·FANTASY·SF
        when(videoBatchLoader.genres(List.of(VIDEO_ID), "ko")).thenReturn(Map.of(VIDEO_ID, List.of("SF/판타지", "드라마")));
        when(videoBatchLoader.genres(List.of(VIDEO_ID), "en")).thenReturn(Map.of(VIDEO_ID, List.of("Fantasy", "Sci-Fi", "Drama")));
        when(videoBatchLoader.genres(List.of(VIDEO_ID), "ja")).thenReturn(Map.of(VIDEO_ID, List.of("ファンタジー", "SF", "ドラマ")));
        when(videoBatchLoader.genreCodes(List.of(VIDEO_ID))).thenReturn(Map.of(VIDEO_ID, List.of("DRAMA", "FANTASY", "SF")));
        GenreCode drama = code("DRAMA", "드라마", "Drama", "ドラマ", "剧情");
        GenreCode fantasy = code("FANTASY", "판타지", "Fantasy", "ファンタジー", "奇幻");
        GenreCode sf = code("SF", "SF", "Sci-Fi", "SF", "科幻");
        when(genreCodeRepository.findAll()).thenReturn(List.of(drama, fantasy, sf));
        List<GenreNameCodeRow> mappings = List.of(row("드라마", "DRAMA"), row("SF/판타지", "FANTASY"), row("SF/판타지", "SF"));
        when(genreCodeRepository.findGenreNameCodes()).thenReturn(mappings);
        when(translatedTitleLoader.titles(anyCollection(), eq("en"))).thenReturn(Map.of(VIDEO_ID, "My Dream for You"));
        when(translatedTitleLoader.titles(anyCollection(), eq("ja"))).thenReturn(Map.of(VIDEO_ID, "君へと続く僕のドリーム"));
    }

    @Test
    void 영상_추천은_제목_장르_설명_추천_이유를_요청_언어로_보여_준다() {
        RecommendationResponse en = recommendationService.recommend(List.of("drama"), List.of("Drama"), 4, null, "en").get(0);
        RecommendationResponse ja = recommendationService.recommend(List.of("drama"), List.of("Drama"), 4, null, "ja").get(0);

        assertThat(en.title()).isEqualTo("My Dream for You");
        assertThat(en.subtitle()).isEqualTo("Drama | 2026");
        assertThat(en.tags()).containsExactly("K-Video", "Drama", "Fantasy", "Sci-Fi");
        assertThat(en.description()).isEqualTo("My Dream for You is selected from the K-Video catalog based on your preferences.");
        assertThat(en.reasons()).containsExactly("K-Video", "Drama");

        assertThat(ja.title()).isEqualTo("君へと続く僕のドリーム");
        assertThat(ja.subtitle()).isEqualTo("ドラマ | 2026");
        assertThat(ja.tags()).containsExactly("K-Video", "Drama", "ファンタジー", "SF", "ドラマ");
        assertThat(ja.reasons()).containsExactly("K-Video", "ドラマ");
    }

    @Test
    void 취향_태그는_어느_언어로_저장했든_같은_장르로_맞고_이유는_요청_언어로_보여_준다() {
        for (String tag : List.of("드라마", "Drama", "ドラマ", "剧情", "DRAMA")) {
            List<RecommendationResponse> result = recommendationService.recommend(List.of("drama"), List.of(tag), 4, null, "en");
            assertThat(result).as(tag).extracting(RecommendationResponse::id).containsExactly("video-101");
            assertThat(result.get(0).reasons()).as(tag).containsExactly("K-Video", "Drama");
        }
        // 원본 묶음 이름(SF/판타지)과 나뉜 이름(Sci-Fi) 모두 같은 영상에 맞는다
        assertThat(recommendationService.recommend(List.of("drama"), List.of("SF/판타지"), 4, null, "en")).hasSize(1);
        assertThat(recommendationService.recommend(List.of("drama"), List.of("Sci-Fi"), 4, null, "en")).hasSize(1);
        assertThat(recommendationService.recommend(List.of("drama"), List.of("Comedy"), 4, null, "en")).isEmpty();
    }

    @Test
    void 취향_태그_목록은_lang_이_없으면_원본_이름이고_있으면_요청_언어_이름이다() {
        assertThat(recommendationService.availableTags(List.of("drama"), null)).containsExactly("SF/판타지", "드라마");
        assertThat(recommendationService.availableTags(List.of("drama"), "en")).containsExactly("Drama", "Fantasy", "Sci-Fi");
    }

    @Test
    void 곡_추천은_곡_제목과_가수_이름을_번역하고_아티스트_추천은_부제목을_요청_언어로_보여_준다() {
        Artist artist = Artist.builder().content(content(201, "ARTIST")).name("샤이니").isGroup(true)
                .externalArtistId("artist-shinee").build();
        ReflectionTestUtils.setField(artist, "artistId", 21);
        Song song = Song.builder().content(content(301, "SONG")).artist(artist).title("링딩동").build();
        ReflectionTestUtils.setField(song, "songId", 31);
        when(songRepository.findAllRecommendationRows()).thenReturn(List.of(row(song)));
        when(songRepository.findBySongIdIn(List.of(31))).thenReturn(List.of(song));
        when(artistRepository.findAll()).thenReturn(List.of(artist));
        when(songRepository.findDistinctArtistIds()).thenReturn(List.of(21));
        when(translatedTitleLoader.titles(anyCollection(), eq("en"))).thenReturn(Map.of(301, "Ring Ding Dong", 201, "SHINee"));

        List<RecommendationResponse> result = recommendationService.recommend(List.of("kpop"), List.of("Group"), 4, null, "en");
        RecommendationResponse songItem = result.stream().filter(r -> r.id().equals("song-31")).findFirst().orElseThrow();
        RecommendationResponse artistItem = result.stream().filter(r -> r.id().equals("artist-21")).findFirst().orElseThrow();
        RecommendationResponse artistJa = recommendationService.recommend(List.of("idol"), List.of("グループ"), 4, null, "ja").get(0);

        assertThat(songItem.title()).isEqualTo("Ring Ding Dong");
        assertThat(songItem.subtitle()).isEqualTo("SHINee");
        assertThat(songItem.description()).isEqualTo("Ring Ding Dong connects you with SHINee and the K-POP catalog.");
        assertThat(artistItem.title()).isEqualTo("SHINee");
        assertThat(artistItem.subtitle()).isEqualTo("K-POP group");
        assertThat(artistJa.subtitle()).isEqualTo("K-POPグループ");
        assertThat(artistJa.reasons()).contains("関連コンテンツあり");
    }

    @Test
    void 관련작_추천은_요청_언어로_조회하고_설명도_요청_언어로_보여_준다() {
        RelatedContentResponse related = new RelatedContentResponse(30, "MOVIE", "非常宣言", null, null, "CO_STAR",
                List.of(new SharedActorResponse(1, "임시완", "임시완")));
        when(videoRepository.existsById(1351)).thenReturn(true);
        when(relatedVideoService.getRelated(eq(1351), eq("ja"), any())).thenReturn(new PageImpl<>(List.of(related)));

        RecommendationResponse item = recommendationService.recommend(null, null, 5, 1351, "ja").get(0);

        assertThat(item.title()).isEqualTo("非常宣言");
        assertThat(item.subtitle()).isEqualTo("映画");
        assertThat(item.description()).isEqualTo("共演俳優: 임시완");
        assertThat(item.tags()).containsExactly("K-Video", "Movie");
    }

    private static Content content(Integer contentId, String subcategoryCode) {
        Subcategory subcategory = Subcategory.builder().category(Category.builder().code("K-CULTURE").build())
                .code(subcategoryCode).build();
        Content content = Content.builder().subcategory(subcategory).build();
        ReflectionTestUtils.setField(content, "contentId", contentId);
        return content;
    }

    private static GenreCode code(String code, String ko, String en, String ja, String zh) {
        GenreCode genreCode = mock(GenreCode.class);
        when(genreCode.getCode()).thenReturn(code);
        when(genreCode.getNameKo()).thenReturn(ko);
        when(genreCode.getNameEn()).thenReturn(en);
        when(genreCode.getNameJa()).thenReturn(ja);
        when(genreCode.getNameZh()).thenReturn(zh);
        Map.of("ko", ko, "en", en, "ja", ja, "zh", zh)
                .forEach((language, name) -> when(genreCode.nameFor(language)).thenReturn(name));
        return genreCode;
    }

    private static GenreNameCodeRow row(String genreName, String code) {
        GenreNameCodeRow row = mock(GenreNameCodeRow.class);
        when(row.getGenreName()).thenReturn(genreName);
        when(row.getCode()).thenReturn(code);
        return row;
    }
    // 엔티티로 만든 테스트 영상을 추천 후보 행(프로젝션)으로 바꾼다
    private static VideoRecommendationRow row(Video video) {
        return new VideoRecommendationRow(video.getContentId(), video.getTitle(), video.getDirector(),
                video.getContent().getSubcategory().getCode(), video.getVoteAverage(), video.getVoteCount());
    }

    // 엔티티로 만든 테스트 곡을 추천 후보 행(프로젝션)으로 바꾼다
    private static SongRecommendationRow row(Song song) {
        return new SongRecommendationRow(song.getSongId(), song.getTitle(), song.getFeaturing(),
                song.getArtist().getArtistId(), song.getArtist().getName(), song.getArtist().getIsGroup());
    }
}
