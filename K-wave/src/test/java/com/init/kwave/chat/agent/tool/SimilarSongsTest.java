package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.song.dto.OstVideoResponse;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.song.repository.SongScoreRow;
import com.init.kwave.song.service.SongService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SimilarSongsTest {

    // 서랍: sad 0.96 · calm 0.95 · romantic 0.92 로 거의 같다
    private static final Map<String, Double> DRAWER_MOOD = Map.of("happy", 0.09, "sad", 0.96, "calm", 0.95, "intense", 0.05, "romantic", 0.92);
    private static final Map<String, Double> INDIE = Map.of("Indie", 0.36, "Rock", 0.32, "Ballad", 0.16);
    private static final int OUR_BELOVED_SUMMER = 1716;
    private static final int MY_DEMON = 2000;

    private final ObjectMapper mapper = new ObjectMapper();
    private final SongRepository songs = mock(SongRepository.class);
    private final ContentRelationRepository relations = mock(ContentRelationRepository.class);
    private final SongSimilarityIndex index = new SongSimilarityIndex(songs, relations);
    private final SongService songService = mock(SongService.class);

    // 1 서랍(그 해 우리는 OST) 기준. 2 같은 드라마 다른 곡(가장 가까움), 3·4 마이데몬 두 곡, 5 다른 앨범에 실린 같은 서랍,
    // 6 점수 없는 곡, 7 OST 아닌 곡, 8 분위기가 전혀 다른 곡
    private void givenSongs() {
        when(songs.findAllScoreRows()).thenReturn(List.of(
                new SongScoreRow(1, 101, 81, "서랍", DRAWER_MOOD, INDIE),
                new SongScoreRow(2, 102, 90, "Maybe if", DRAWER_MOOD, INDIE),
                new SongScoreRow(3, 103, 81, "The way to lose you", sadder(0.01), INDIE),
                new SongScoreRow(4, 104, 81, "방법", sadder(0.02), INDIE),
                new SongScoreRow(5, 105, 81, "서랍 ", DRAWER_MOOD, INDIE),
                new SongScoreRow(6, 106, 50, "No scores", null, null),
                new SongScoreRow(7, 107, 60, "Not an OST", sadder(0.05), INDIE),
                new SongScoreRow(8, 108, 70, "Happy song", Map.of("happy", 1.0), Map.of("Dance", 1.0))));
        when(relations.findByRelationType("OST_OF")).thenReturn(List.of(
                ost(OUR_BELOVED_SUMMER, 101), ost(OUR_BELOVED_SUMMER, 102), ost(MY_DEMON, 103), ost(MY_DEMON, 104)));
    }

    @Test
    void 기준_곡의_드라마_곡과_같은_곡은_빼고_가까운_순으로_한_작품에서_한_곡만_고른다() {
        givenSongs();

        assertThat(index.similar(1, false, 5)).extracting(SongSimilarityIndex.Match::songId).containsExactly(3, 7, 8);
        assertThat(index.similar(1, false, 5).get(0).ostOf()).containsExactly(MY_DEMON);
    }

    @Test
    void OST_만_고르면_OST_아닌_곡은_빠지고_개수_제한을_지킨다() {
        givenSongs();

        assertThat(index.similar(1, true, 5)).extracting(SongSimilarityIndex.Match::songId).containsExactly(3);
        assertThat(index.similar(1, false, 1)).extracting(SongSimilarityIndex.Match::songId).containsExactly(3);
    }

    @Test
    void 점수가_없는_곡은_비교하지_않는다() {
        givenSongs();

        assertThat(index.hasScores(6)).isFalse();
        assertThat(index.similar(6, false, 5)).isEmpty();
        assertThat(index.similar(1, false, 8)).extracting(SongSimilarityIndex.Match::songId).doesNotContain(6);
    }

    @Test
    void 장르_점수는_분위기보다_덜_본다() {
        double[] a = SongSimilarityIndex.vector(Map.of("sad", 1.0), Map.of("Rock", 1.0));
        double[] moodApart = SongSimilarityIndex.vector(Map.of("sad", 0.0), Map.of("Rock", 1.0));
        double[] genreApart = SongSimilarityIndex.vector(Map.of("sad", 1.0), Map.of("Rock", 0.0));

        assertThat(SongSimilarityIndex.distance(a, moodApart)).isEqualTo(1.0);
        assertThat(SongSimilarityIndex.distance(a, genreApart)).isEqualTo(0.5);
        assertThat(SongSimilarityIndex.vector(Map.of("sad", 1.0), Map.of())).isNull();
    }

    @Test
    void 도구는_기준_곡과_결과에_어느_작품_OST_인지_붙이고_곡과_작품_카드를_준다() {
        SongSimilarityIndex mocked = mock(SongSimilarityIndex.class);
        SongResponse drawer = song(13565, "Drawer");
        SongResponse heize = song(200, "Can You See My Heart");
        when(songService.getSong(13565, "en")).thenReturn(drawer);
        when(mocked.hasScores(13565)).thenReturn(true);
        when(mocked.similar(13565, true, 5)).thenReturn(List.of(new SongSimilarityIndex.Match(200, heize.contentId(), Set.of(3000), 0.05)));
        when(songService.getSongsInOrder(List.of(200), "en")).thenReturn(List.of(heize));
        when(songService.getOstVideosOfSongs(List.of(heize.contentId(), drawer.contentId()), "en")).thenReturn(Map.of(
                drawer.contentId(), List.of(new OstVideoResponse(OUR_BELOVED_SUMMER, "DRAMA", "Our Beloved Summer", 2021, null, null)),
                heize.contentId(), List.of(new OstVideoResponse(3000, "DRAMA", "Hotel Del Luna", 2019, "https://img/p.jpg", null))));

        ToolResult result = new FindSimilarSongsTool(songService, mocked).execute(args(Map.of("songId", 13565, "ostOnly", true)), "en");

        assertThat(result.summary().toString())
                .contains("base={songId=13565, title=Drawer", "ostOf=[{videoId=1716, title=Our Beloved Summer, type=drama, year=2021}]")
                .contains("results=[{songId=200, title=Can You See My Heart", "ostOf=[{videoId=3000, title=Hotel Del Luna, type=drama, year=2019}]");
        assertThat(result.cards()).extracting(RecommendationResponse::id).containsExactly("song-200", "video-3000");
        assertThat(result.cards().get(1).contentType()).isEqualTo("drama");
        assertThat(result.pinFirst()).isFalse();
        // 기준 곡 카드는 답에 이름이 나와도 보여 주지 않는다 (#171)
        assertThat(result.hiddenCardIds()).containsExactly("song-13565");
    }

    @Test
    void 점수가_없는_곡이면_찾을_수_없다고_알린다() {
        SongSimilarityIndex mocked = mock(SongSimilarityIndex.class);
        when(songService.getSong(13565, "en")).thenReturn(song(13565, "Drawer"));
        when(mocked.hasScores(13565)).thenReturn(false);

        ToolResult result = new FindSimilarSongsTool(songService, mocked).execute(args(Map.of("songId", 13565)), "en");

        assertThat(result.summary().toString()).contains("note=This song has no mood or genre scores");
        assertThat(result.cards()).isEmpty();
        assertThat(result.hiddenCardIds()).containsExactly("song-13565");
    }

    @Test
    void 곡_번호가_없으면_오류이고_개수는_8개까지() {
        FindSimilarSongsTool tool = new FindSimilarSongsTool(songService, index);
        assertThatThrownBy(() -> tool.execute(args(Map.of()), "en")).isInstanceOf(IllegalArgumentException.class);

        SongSimilarityIndex mocked = mock(SongSimilarityIndex.class);
        when(songService.getSong(13565, "en")).thenReturn(song(13565, "Drawer"));
        when(mocked.hasScores(13565)).thenReturn(true);
        new FindSimilarSongsTool(songService, mocked).execute(args(Map.of("songId", 13565, "limit", 50)), "en");
        org.mockito.Mockito.verify(mocked).similar(13565, false, 8);
    }

    private JsonNode args(Map<String, Object> values) {
        return mapper.valueToTree(values);
    }

    private static Map<String, Double> sadder(double d) {
        return Map.of("happy", 0.09, "sad", 0.96 + d, "calm", 0.95, "intense", 0.05, "romantic", 0.92);
    }

    private static ContentRelation ost(int videoContentId, int songContentId) {
        return ContentRelation.builder().sourceContentId(videoContentId).targetContentId(songContentId).relationType("OST_OF").build();
    }

    private static SongResponse song(int songId, String title) {
        return new SongResponse(songId, songId + 100000, title, "en", null, LocalDate.of(2021, 12, 1), null, 81, "10CM",
                null, null, "Ballad", null, "sad", null, null, null, null, null, null, null);
    }
}
