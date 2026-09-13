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
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.GenreRepository;
import com.init.kwave.video.repository.VideoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecommendationServiceTest {

    @Mock
    private VideoRepository videoRepository;

    @Mock
    private GenreRepository genreRepository;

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

        when(videoRepository.findAll()).thenReturn(List.of(video));
        when(genreRepository.findAllByContentIdIn(List.of(101))).thenReturn(List.of(contentGenre(101, "Thriller")));
        when(contentRelationRepository.findAllByContentIdIn(List.of(101))).thenReturn(List.of());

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
        assertThat(recommendationService.availableTags(List.of("video"))).contains("Thriller").doesNotContain("Movie", "K-Video");
        when(genreRepository.findAllByContentIdIn(List.of(101))).thenReturn(List.of(contentGenre(101, "로맨스")));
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

        when(songRepository.findAll()).thenReturn(List.of(song));
        when(artistRepository.findAll()).thenReturn(List.of(artist));
        when(songRepository.findDistinctArtistIds()).thenReturn(List.of(21));
        when(contentRelationRepository.findAllByContentIdIn(List.of(301))).thenReturn(List.of());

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

    // 배치 장르 조회(findAllByContentIdIn)가 돌려주는 프로젝션을 흉내 낸다
    private GenreRepository.ContentGenre contentGenre(Integer contentId, String genreName) {
        return new GenreRepository.ContentGenre() {
            @Override
            public Integer getContentId() {
                return contentId;
            }

            @Override
            public String getGenreName() {
                return genreName;
            }
        };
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
}
