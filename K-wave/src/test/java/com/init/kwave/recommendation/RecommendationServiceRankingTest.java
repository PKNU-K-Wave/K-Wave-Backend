package com.init.kwave.recommendation;

import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.recommendation.service.RecommendationService;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.video.dto.RelatedContentResponse;
import com.init.kwave.video.dto.SharedActorResponse;
import com.init.kwave.video.entity.Video;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.video.repository.GenreCodeRepository;
import com.init.kwave.video.repository.VideoRecommendationRow;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.RelatedVideoService;
import com.init.kwave.video.service.VideoBatchLoader;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecommendationServiceRankingTest {

    @Mock
    private VideoRepository videoRepository;
    @Mock
    private VideoBatchLoader videoBatchLoader;
    @Mock
    private GenreCodeRepository genreCodeRepository;
    @Mock
    private TranslatedTitleLoader translatedTitleLoader;
    @Mock
    private SongRepository songRepository;
    @Mock
    private ArtistRepository artistRepository;
    @Mock
    private ContentRelationRepository contentRelationRepository;
    @Mock
    private RelatedVideoService relatedVideoService;

    @InjectMocks
    private RecommendationService recommendationService;

    @Test
    void 조건이_없으면_빈_결과_대신_영상을_추천한다() {
        Video drama = video(1, "가 드라마", "8.5", 500);
        videos(drama);

        List<RecommendationResponse> result = recommendationService.recommend(null, null, 12);

        assertThat(result).extracting(RecommendationResponse::id).containsExactly("video-1");
    }

    @Test
    void 점수가_같으면_투표가_충분하고_평점이_높은_작품이_먼저다() {
        Video fewVotes = video(1, "#가나다", "9.5", 5);
        Video popularLow = video(2, "나 작품", "7.0", 900);
        Video popularHigh = video(3, "다 작품", "8.8", 400);
        videos(fewVotes, popularLow, popularHigh);

        List<RecommendationResponse> result = recommendationService.recommend(List.of("video"), null, 12);

        assertThat(result).extracting(RecommendationResponse::contentId).containsExactly(3, 2, 1);
    }

    @Test
    void 관계_이름은_태그로_나오지_않는다() {
        Video drama = video(1, "드라마", "8.0", 100);
        videos(drama);
        // 1번 영상이 다른 콘텐츠와 CO_STAR 연관관계의 출발점
        when(contentRelationRepository.findSourceContentIdsIn(anyCollection())).thenReturn(List.of(1));

        RecommendationResponse item = recommendationService.recommend(List.of("video"), null, 12).get(0);

        assertThat(item.tags()).doesNotContain("Co Star", "Ost Of");
        assertThat(item.reasons()).contains("Connected culture");
        assertThat(recommendationService.availableTags(List.of("video"), null)).doesNotContain("Co Star", "Ost Of");
    }

    @Test
    void contentId_를_주면_같은_배우가_나온_작품을_추천한다() {
        RelatedContentResponse related = new RelatedContentResponse(30, "MOVIE", "비상선언",
                "https://image.tmdb.org/t/p/original/a.jpg", "https://image.tmdb.org/t/p/w342/a.jpg", "CO_STAR",
                List.of(new SharedActorResponse(1, "임시완", "임시완"), new SharedActorResponse(2, "이병헌", "이병헌")));
        when(videoRepository.existsById(1351)).thenReturn(true);
        when(relatedVideoService.getRelated(eq(1351), any(), any())).thenReturn(new PageImpl<>(List.of(related)));

        RecommendationResponse item = recommendationService.recommend(null, null, 5, 1351, "en").get(0);

        assertThat(item.contentId()).isEqualTo(30);
        assertThat(item.contentType()).isEqualTo("movie");
        assertThat(item.reasons()).containsExactly("임시완", "이병헌");
        assertThat(item.thumbnailUrl()).contains("/w342/");
    }

    @Test
    void 영상이_아닌_contentId_면_404_예외() {
        when(videoRepository.existsById(99999999)).thenReturn(false);

        assertThatThrownBy(() -> recommendationService.recommend(null, null, 5, 99999999, "en"))
                .isInstanceOf(EntityNotFoundException.class);
    }

    private Video video(int contentId, String title, String voteAverage, int voteCount) {
        Video video = mock(Video.class);
        Content content = mock(Content.class);
        Subcategory subcategory = mock(Subcategory.class);
        lenient().when(video.getContentId()).thenReturn(contentId);
        lenient().when(video.getContent()).thenReturn(content);
        lenient().when(content.getSubcategory()).thenReturn(subcategory);
        lenient().when(subcategory.getCode()).thenReturn("DRAMA");
        lenient().when(video.getTitle()).thenReturn(title);
        lenient().when(video.getVoteAverage()).thenReturn(new BigDecimal(voteAverage));
        lenient().when(video.getVoteCount()).thenReturn(voteCount);
        return video;
    }
    // 추천 후보(프로젝션 행)와 상위 결과 응답용 엔티티 조회를 함께 흉내 낸다
    private void videos(Video... videos) {
        List<VideoRecommendationRow> rows = java.util.Arrays.stream(videos).map(RecommendationServiceRankingTest::row).toList();
        when(videoRepository.findAllRecommendationRows()).thenReturn(rows);
        when(videoRepository.findByContentIdIn(anyList())).thenReturn(List.of(videos));
    }

    // 엔티티로 만든 테스트 영상을 추천 후보 행(프로젝션)으로 바꾼다
    private static VideoRecommendationRow row(Video video) {
        return new VideoRecommendationRow(video.getContentId(), video.getTitle(), video.getDirector(),
                video.getContent().getSubcategory().getCode(), video.getVoteAverage(), video.getVoteCount());
    }
}
