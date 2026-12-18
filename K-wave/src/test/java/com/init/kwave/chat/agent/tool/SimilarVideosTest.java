package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.video.dto.VideoSummaryResponse;
import com.init.kwave.video.entity.VideoSimilar;
import com.init.kwave.video.repository.VideoSimilarRepository;
import com.init.kwave.video.service.VideoService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SimilarVideosTest {

    private static final int CLOY = 1;

    private final ObjectMapper mapper = new ObjectMapper();
    private final VideoService videoService = mock(VideoService.class);
    private final VideoSimilarRepository similars = mock(VideoSimilarRepository.class);
    private final FindSimilarVideosTool tool = new FindSimilarVideosTool(videoService, similars);

    private void givenNeighbors() {
        when(videoService.getVideosInOrder(List.of(CLOY), "en")).thenReturn(List.of(
                summary(CLOY, "DRAMA", "Crash Landing on You", 1, "DRAMA", "COMEDY")));
        when(similars.findByContentIdOrderByScoreDescSimilarContentIdAsc(CLOY)).thenReturn(List.of(
                new VideoSimilar(CLOY, 2, 1, 0.91), new VideoSimilar(CLOY, 3, 1, 0.9), new VideoSimilar(CLOY, 4, 2, 0.88),
                new VideoSimilar(CLOY, 5, 3, 0.85), new VideoSimilar(CLOY, 6, 4, 0.8)));
        when(videoService.getVideosInOrder(List.of(2, 3, 4, 5, 6), "en")).thenReturn(List.of(
                summary(2, "DRAMA", "Hometown Cha-Cha-Cha", 2, "DRAMA", "COMEDY"),
                summary(3, "MOVIE", "A Movie", 1, "COMEDY"),
                summary(4, "DRAMA", "A Thriller Drama", 1, "DRAMA", "THRILLER"),
                summary(5, "DRAMA", "No OST Drama", 0, "COMEDY"),
                summary(6, "DRAMA", "Twenty Again", 3, "COMEDY", "ROMANCE")));
    }

    @Test
    void 비슷한_순서를_지키며_유형_빼는_장르_OST_조건으로_거른다() {
        givenNeighbors();

        ToolResult result = tool.execute(args(Map.of("videoId", CLOY, "videoType", "drama",
                "excludeGenres", List.of("THRILLER"), "hasOst", true)), "en");

        assertThat(result.cards()).extracting(RecommendationResponse::id).containsExactly("video-2", "video-6");
        // 기준 작품 카드는 답에 이름이 나와도 보여 주지 않는다 (#171)
        assertThat(result.hiddenCardIds()).containsExactly("video-1");
        assertThat(result.cards().get(0).contentType()).isEqualTo("drama");
        assertThat(result.summary().toString())
                .contains("base={videoId=1, title=Crash Landing on You, type=drama, year=2019, genres=[DRAMA, COMEDY]}")
                .contains("{videoId=2, title=Hometown Cha-Cha-Cha, type=drama, year=2019, genres=[DRAMA, COMEDY], hasOst=true}");
    }

    @Test
    void 요청_장르를_모두_가진_작품만_개수_제한까지() {
        givenNeighbors();

        ToolResult both = tool.execute(args(Map.of("videoId", CLOY, "genres", List.of("COMEDY", "ROMANCE"))), "en");
        ToolResult two = tool.execute(args(Map.of("videoId", CLOY, "limit", 2)), "en");

        assertThat(both.cards()).extracting(RecommendationResponse::id).containsExactly("video-6");
        assertThat(two.cards()).extracting(RecommendationResponse::id).containsExactly("video-2", "video-3");
    }

    @Test
    void 비슷한_작품_목록이_없거나_조건에_맞는_작품이_없으면_알린다() {
        when(videoService.getVideosInOrder(List.of(9), "en")).thenReturn(List.of(summary(9, "MOVIE", "New Film", 0, "DRAMA")));

        ToolResult none = tool.execute(args(Map.of("videoId", 9)), "en");

        assertThat(none.summary().toString()).contains("note=K-Wave has no similar-title list for this title.");
        assertThat(none.cards()).isEmpty();
        assertThat(none.hiddenCardIds()).containsExactly("video-9");

        givenNeighbors();
        ToolResult noMatch = tool.execute(args(Map.of("videoId", CLOY, "genres", List.of("HORROR"))), "en");
        assertThat(noMatch.summary().toString()).contains("note=No similar title matches these conditions.");
        assertThat(noMatch.cards()).isEmpty();
        assertThat(noMatch.hiddenCardIds()).containsExactly("video-1");
    }

    @Test
    void 없는_작품이나_잘못된_값은_오류다() {
        assertThatThrownBy(() -> tool.execute(args(Map.of("videoId", 404)), "en")).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> tool.execute(args(Map.of()), "en")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tool.execute(args(Map.of("videoId", CLOY, "videoType", "show")), "en"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private JsonNode args(Map<String, Object> values) {
        return mapper.valueToTree(values);
    }

    private static VideoSummaryResponse summary(int contentId, String type, String title, int ostCount, String... genreCodes) {
        return new VideoSummaryResponse(contentId, type, title, "plot", null, "en", LocalDate.of(2019, 12, 14), null, 100,
                "director", null, null, null, List.of(genreCodes), List.of(genreCodes), List.of(), 0, ostCount);
    }
}
