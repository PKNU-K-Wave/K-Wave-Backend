package com.init.kwave.recommendation;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.Category;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.recommendation.service.RecommendationService;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRecommendationRow;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.video.entity.Video;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.video.repository.GenreCodeRepository;
import com.init.kwave.video.repository.VideoRecommendationRow;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.RelatedVideoService;
import com.init.kwave.video.service.VideoBatchLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecommendationServiceTest {

    @Mock
    private VideoRepository videoRepository;

    @Mock
    private VideoBatchLoader videoBatchLoader;

    @Mock
    private GenreCodeRepository genreCodeRepository;

    @Mock
    private TranslatedTitleLoader translatedTitleLoader;

    @Mock
    private RelatedVideoService relatedVideoService;

    @Mock
    private SongRepository songRepository;

    @Mock
    private ArtistRepository artistRepository;

    @Mock
    private ContentRelationRepository contentRelationRepository;

    @InjectMocks
    private RecommendationService recommendationService;

    @Test
    void recommendsVideoByGenre() {
        Content content = content(101, "MOVIE");
        Video video = Video.builder()
                .content(content)
                .title("Parasite")
                .director("Bong Joon-ho")
                .posterUrl("poster.jpg")
                .build();
        ReflectionTestUtils.setField(video, "contentId", 101);

        when(videoRepository.findAllRecommendationRows()).thenReturn(List.of(row(video)));
        when(videoRepository.findByContentIdIn(List.of(101))).thenReturn(List.of(video));
        when(videoBatchLoader.genres(List.of(101), "ko")).thenReturn(Map.of(101, List.of("Thriller")));
        when(videoBatchLoader.genres(List.of(101), "en")).thenReturn(Map.of(101, List.of("Thriller")));

        List<RecommendationResponse> result = recommendationService.recommend(
                List.of("video"),
                List.of("Thriller"),
                4
        );

        assertThat(result).hasSize(1);
        assertThat(result.get(0).id()).isEqualTo("video-101");
        assertThat(result.get(0).score()).isEqualTo(11);
        assertThat(result.get(0).reasons()).contains("K-Video", "Thriller");
        assertThat(recommendationService.recommend(List.of("video"), List.of("Romance"), 4)).isEmpty();
        assertThat(recommendationService.availableTags(List.of("video"), null)).contains("Thriller").doesNotContain("Movie", "K-Video");
        when(videoBatchLoader.genres(List.of(101), "ko")).thenReturn(Map.of(101, List.of("로맨스")));
        assertThat(recommendationService.recommend(List.of("video"), List.of("Romance"), 4)).hasSize(1);
    }

    @Test
    void returnsSongAndArtistWithNavigationIds() {
        Content artistContent = content(201, "ARTIST");
        Artist artist = Artist.builder()
                .content(artistContent)
                .name("aespa")
                .isGroup(true)
                .externalArtistId("artist-aespa")
                .repImgUrl("aespa.jpg")
                .build();
        ReflectionTestUtils.setField(artist, "artistId", 21);

        Content songContent = content(301, "SONG");
        Song song = Song.builder()
                .content(songContent)
                .artist(artist)
                .title("Supernova")
                .albumImgUrl("supernova.jpg")
                .build();
        ReflectionTestUtils.setField(song, "songId", 31);

        when(songRepository.findAllRecommendationRows()).thenReturn(List.of(row(song)));
        when(songRepository.findBySongIdIn(List.of(31))).thenReturn(List.of(song));
        when(artistRepository.findAll()).thenReturn(List.of(artist));
        when(songRepository.findDistinctArtistIds()).thenReturn(List.of(21));

        List<RecommendationResponse> result = recommendationService.recommend(
                List.of("kpop"),
                List.of("Group"),
                4
        );

        assertThat(result).extracting(RecommendationResponse::id)
                .containsExactlyInAnyOrder("song-31", "artist-21");
        assertThat(result).filteredOn(item -> item.id().equals("song-31"))
                .extracting(RecommendationResponse::contentId)
                .containsExactly(301);
        assertThat(result).filteredOn(item -> item.id().equals("artist-21"))
                .extracting(RecommendationResponse::domainId)
                .containsExactly(21);
    }

    private Content content(Integer contentId, String subcategoryCode) {
        Category category = Category.builder().code("K-CULTURE").build();
        Subcategory subcategory = Subcategory.builder()
                .category(category)
                .code(subcategoryCode)
                .build();
        Content content = Content.builder().subcategory(subcategory).build();
        ReflectionTestUtils.setField(content, "contentId", contentId);
        return content;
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
