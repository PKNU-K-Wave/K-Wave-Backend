package com.init.kwave.recommendation;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.content.entity.Content;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.recommendation.service.RecommendationService;
import com.init.kwave.song.repository.SongRecommendationRow;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.video.repository.GenreCodeRepository;
import com.init.kwave.video.repository.VideoRecommendationRow;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.RelatedVideoService;
import com.init.kwave.video.service.VideoBatchLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// #110: 추천 후보는 필요한 컬럼만 읽고(프로젝션), 엔티티는 상위 limit 개만 읽는지 확인한다
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RecommendationCandidateLoadingTest {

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

    @Test
    @SuppressWarnings("unchecked")
    void 곡_후보는_프로젝션으로_읽고_엔티티는_상위_limit_개만_읽는다() {
        // 곡 30개, 점수가 모두 같아 제목 순으로 상위 3개(곡 00·01·02)가 뽑힌다
        List<SongRecommendationRow> rows = IntStream.range(0, 30)
                .mapToObj(i -> new SongRecommendationRow(100 + i, String.format("곡 %02d", i), null, 7, "가수", true))
                .toList();
        when(songRepository.findAllRecommendationRows()).thenReturn(rows);
        when(songRepository.findBySongIdIn(anyCollection())).thenReturn(List.of());

        recommendationService.recommend(List.of("song"), null, 3, null, "en");

        ArgumentCaptor<Collection<Integer>> ids = ArgumentCaptor.forClass(Collection.class);
        verify(songRepository).findBySongIdIn(ids.capture());
        assertThat(ids.getValue()).containsExactly(100, 101, 102);
        verify(songRepository, never()).findAll();
    }

    @Test
    void 후보를_읽은_뒤_지워져_엔티티가_없는_곡은_건너뛴다() {
        when(songRepository.findAllRecommendationRows())
                .thenReturn(List.of(new SongRecommendationRow(100, "곡", null, 7, "가수", true)));
        when(songRepository.findBySongIdIn(anyCollection())).thenReturn(List.of());

        assertThat(recommendationService.recommend(List.of("song"), null, 3, null, "en")).isEmpty();
    }

    @Test
    void 영상_후보도_프로젝션으로_읽고_연관_여부는_ID_만_조회한다() {
        List<VideoRecommendationRow> rows = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            rows.add(new VideoRecommendationRow(i, "영상 " + i, null, "DRAMA", new BigDecimal("8.0"), 100));
        }
        when(videoRepository.findAllRecommendationRows()).thenReturn(rows);
        // 3번 영상만 다른 콘텐츠와 연관관계가 있다 → +2 점이라 맨 앞
        when(contentRelationRepository.findTargetContentIdsIn(anyCollection())).thenReturn(List.of(3));
        when(videoRepository.findByContentIdIn(anyList())).thenReturn(List.of());

        recommendationService.recommend(List.of("drama"), null, 2, null, "en");

        verify(videoRepository).findByContentIdIn(List.of(3, 1));
        verify(videoRepository, never()).findAll();
        verify(contentRelationRepository, never()).findAllByContentIdIn(any());
    }

    @Test
    void 아티스트_추천은_엔티티를_그대로_쓴다() {
        Content content = mock(Content.class);
        when(content.getContentId()).thenReturn(10);
        Artist artist = mock(Artist.class);
        when(artist.getArtistId()).thenReturn(1);
        when(artist.getContent()).thenReturn(content);
        when(artist.getName()).thenReturn("aespa");
        when(artistRepository.findAll()).thenReturn(List.of(artist));

        recommendationService.recommend(List.of("idol"), null, 3, null, "en");

        verify(songRepository, never()).findAllRecommendationRows();
        verify(songRepository, never()).findBySongIdIn(anyCollection());
        verify(songRepository, never()).findAll();
        verify(videoRepository, never()).findAllRecommendationRows();
    }
}
