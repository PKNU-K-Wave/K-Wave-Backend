package com.init.kwave.recommendation;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.recommendation.personal.ArtistCandidateSource;
import com.init.kwave.recommendation.personal.RecommendationCandidate;
import com.init.kwave.recommendation.personal.RecommendationType;
import com.init.kwave.recommendation.personal.SongCandidateSource;
import com.init.kwave.song.repository.SongCandidateRow;
import com.init.kwave.song.repository.SongRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MusicPopularityTest {

    @Test
    void 청취자_수는_로그로_0에서_1_사이에_맞춘다() {
        assertThat(RecommendationCandidate.logScale(1_000_000, 1_000_000)).isEqualTo(1.0);
        assertThat(RecommendationCandidate.logScale(1_000, 1_000_000)).isCloseTo(0.5, within(0.001));
        assertThat(RecommendationCandidate.logScale(null, 1_000_000)).isZero();
        assertThat(RecommendationCandidate.logScale(0, 1_000_000)).isZero();
        assertThat(RecommendationCandidate.logScale(100, 0)).isZero();
    }

    @Test
    void 곡_인기는_일반_곡과_OST를_따로_맞추고_못_찾은_곡은_타이틀곡만_조금_준다() {
        SongRepository songRepository = mock(SongRepository.class);
        ContentRelationRepository relationRepository = mock(ContentRelationRepository.class);
        when(songRepository.findAllCandidateRows()).thenReturn(List.of(
                row(1, 1_000_000, false),
                row(2, 1_000, false),
                row(3, 100_000, false),   // OST 중 최고
                row(4, null, true),
                row(5, null, false)));
        when(relationRepository.findByRelationType("OST_OF")).thenReturn(List.of(
                ContentRelation.builder().sourceContentId(99).targetContentId(3).relationType("OST_OF").build()));
        SongCandidateSource source = new SongCandidateSource(
                songRepository, relationRepository, mock(TranslatedTitleLoader.class));

        Map<Integer, RecommendationCandidate> candidates = byId(source.loadCandidates(RecommendationType.SONG));

        assertThat(candidates.get(1).popularity()).isEqualTo(1.0);
        assertThat(candidates.get(2).popularity()).isCloseTo(0.5, within(0.001));
        assertThat(candidates.get(3).popularity()).isEqualTo(1.0);
        assertThat(candidates.get(4).popularity()).isEqualTo(0.1);
        assertThat(candidates.get(5).popularity()).isZero();
        // 인기 점수는 취향 칸 순서를 정하는 점수(quality 자리)에도 들어간다
        assertThat(candidates.get(2).quality()).isEqualTo(candidates.get(2).popularity());
    }

    @Test
    void 아티스트_인기는_상위_5곡_평균_청취자_수를_로그로_맞춘다() {
        ArtistRepository artistRepository = mock(ArtistRepository.class);
        List<Artist> artists = List.of(artist(10, 1_000_000), artist(11, 1_000), artist(12, null));
        when(artistRepository.findAll()).thenReturn(artists);
        ArtistCandidateSource source = new ArtistCandidateSource(artistRepository, mock(TranslatedTitleLoader.class));

        Map<Integer, RecommendationCandidate> candidates = byId(source.loadCandidates(RecommendationType.ARTIST));

        assertThat(candidates.get(10).popularity()).isEqualTo(1.0);
        assertThat(candidates.get(11).popularity()).isCloseTo(0.5, within(0.001));
        assertThat(candidates.get(12).popularity()).isZero();
    }

    private static SongCandidateRow row(int contentId, Integer listeners, boolean titleTrack) {
        return new SongCandidateRow(contentId, contentId, "Dance", null, LocalDate.of(2020, 1, 1), titleTrack, listeners);
    }

    private static Artist artist(int contentId, Integer listeners) {
        Content content = mock(Content.class);
        when(content.getContentId()).thenReturn(contentId);
        Artist artist = Artist.builder().content(content).name("가수").isGroup(true).genres("K-Pop").debutYear(2020).build();
        artist.updateLastfmListeners(listeners);
        return artist;
    }

    private static Map<Integer, RecommendationCandidate> byId(List<RecommendationCandidate> candidates) {
        return candidates.stream().collect(Collectors.toMap(RecommendationCandidate::contentId, Function.identity()));
    }
}
