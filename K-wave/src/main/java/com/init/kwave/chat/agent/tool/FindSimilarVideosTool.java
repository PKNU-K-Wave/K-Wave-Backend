package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.init.kwave.chat.agent.ChatTool;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.video.dto.VideoSummaryResponse;
import com.init.kwave.video.entity.VideoSimilar;
import com.init.kwave.video.repository.VideoSimilarRepository;
import com.init.kwave.video.service.VideoService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.init.kwave.chat.agent.tool.AgentCards.*;
import static com.init.kwave.chat.agent.tool.ToolArgs.*;

/**
 * 비슷한 작품: 개요·한국적 배경 설명·장르를 임베딩해 미리 계산해 둔 목록(video_similar)에서 조건으로 거른다 (#167).
 * 장르 이름만으로 고르면 사랑의 불시착(드라마·코미디)과 비슷한 작품이 사실상 "코미디 드라마 인기순"이 된다.
 * 서버는 모델을 돌리지 않고 목록만 읽는다
 * 기준 작품 카드는 답에 이름이 나와도 보여 주지 않는다 (#171)
 */
@Order(12)
@Component
@RequiredArgsConstructor
class FindSimilarVideosTool implements ChatTool {

    static final int DEFAULT_LIMIT = 5;
    static final int MAX_LIMIT = 8;

    private final VideoService videoService;
    private final VideoSimilarRepository similars;

    @Override
    public String name() {
        return "find_similar_videos";
    }

    @Override
    public String description() {
        return "Dramas or movies whose story and Korean cultural background are closest to a title (by videoId), for 'titles like X' requests. "
                + "Results are ordered from the most similar; narrow them with videoType, genres, excludeGenres and hasOst. "
                + "Get the videoId with search_catalog query first.";
    }

    @Override
    public Map<String, Object> parameters() {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("videoId", integer("videoId of the title the user likes"));
        p.put("videoType", enumOf("Only dramas or only movies", SearchCatalogTool.VIDEO_TYPES));
        p.put("genres", enumArray("Results must have all of these genres", SearchCatalogTool.GENRES));
        p.put("excludeGenres", enumArray("Leave out videos with any of these genres", SearchCatalogTool.GENRES));
        p.put("hasOst", bool("Only videos with an OST (set it when the user also asks for OSTs)"));
        p.put("limit", integer("Max results, default 5, up to 8"));
        return object(p, "videoId");
    }

    @Override
    public ToolResult execute(JsonNode args, String language) {
        Integer videoId = requiredInt(args, "videoId");
        String videoType = optionalEnum(args, "videoType", SearchCatalogTool.VIDEO_TYPES);
        List<String> genres = optionalEnumList(args, "genres", SearchCatalogTool.GENRES);
        List<String> excluded = optionalEnumList(args, "excludeGenres", SearchCatalogTool.GENRES);
        boolean ostOnly = Boolean.TRUE.equals(optionalBool(args, "hasOst"));
        Integer asked = optionalInt(args, "limit");
        int limit = Math.max(1, Math.min(MAX_LIMIT, asked == null ? DEFAULT_LIMIT : asked));

        VideoSummaryResponse base = videoService.getVideosInOrder(List.of(videoId), language).stream().findFirst()
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 영상입니다."));
        Map<String, Object> baseRow = row("videoId", base.contentId(), "title", base.title(), "type", lower(base.type()),
                "year", year(base.releaseDate()), "genres", first(base.genreCodes(), 4));
        List<Integer> neighborIds = similars.findByContentIdOrderByScoreDescSimilarContentIdAsc(videoId).stream()
                .map(VideoSimilar::getSimilarContentId).toList();
        if (neighborIds.isEmpty()) {
            return ToolResult.of(row("base", baseRow, "note", "K-Wave has no similar-title list for this title."), List.of()).hiding("video-" + videoId);
        }
        List<VideoSummaryResponse> found = videoService.getVideosInOrder(neighborIds, language).stream()
                .filter(v -> videoType == null || videoType.equalsIgnoreCase(v.type()))
                .filter(v -> codes(v).containsAll(genres))
                .filter(v -> excluded.stream().noneMatch(codes(v)::contains))
                .filter(v -> !ostOnly || v.ostCount() > 0)
                .limit(limit)
                .toList();
        if (found.isEmpty()) {
            return ToolResult.of(row("base", baseRow, "note", "No similar title matches these conditions."), List.of()).hiding("video-" + videoId);
        }
        List<Map<String, Object>> rows = found.stream().map(v -> row("videoId", v.contentId(), "title", v.title(),
                "type", lower(v.type()), "year", year(v.releaseDate()), "genres", first(v.genreCodes(), 4),
                "hasOst", v.ostCount() > 0)).toList();
        List<RecommendationResponse> cards = found.stream().map(v -> video(v.contentId(), v.type(), v.title(), v.director(),
                v.posterUrl(), v.genres(), v.description())).toList();
        return ToolResult.of(row("base", baseRow, "results", rows), cards).hiding("video-" + videoId);
    }

    private static List<String> codes(VideoSummaryResponse video) {
        return video.genreCodes() == null ? List.of() : video.genreCodes();
    }

    private static String lower(String value) {
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }
}
