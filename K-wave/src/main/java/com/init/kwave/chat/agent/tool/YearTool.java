package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.init.kwave.chat.agent.ChatTool;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.timeline.dto.YearResponse;
import com.init.kwave.timeline.service.TimelineService;
import com.init.kwave.video.dto.VideoSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.init.kwave.chat.agent.tool.AgentCards.*;
import static com.init.kwave.chat.agent.tool.ToolArgs.*;

/** 연도별: 그해 화제작·인기곡·데뷔 아티스트 (타임머신 화면과 같은 데이터) */
@Order(9)
@Component
@RequiredArgsConstructor
class YearTool implements ChatTool {

    static final int LIMIT = 8;
    static final List<String> KINDS = List.of("drama", "movie", "video", "song", "artist");
    private final TimelineService timelineService;

    @Override
    public String name() {
        return "get_year";
    }

    @Override
    public String description() {
        return "What came out in one specific year: popular dramas and movies, popular songs, and K-pop artists who debuted that year. "
                + "Use 'kind' to get only one of them. For a range of years (the 2000s, older or recent ones), "
                + "use search_catalog with yearFrom/yearTo instead of calling this tool year by year.";
    }

    @Override
    public Map<String, Object> parameters() {
        return object(Map.of(
                "year", integer("Year, e.g. 2016"),
                "kind", enumOf("Only this kind", KINDS)), "year");
    }

    @Override
    public ToolResult execute(JsonNode args, String language) {
        int year = requiredInt(args, "year");
        if (year < 1950 || year > 2100) {
            throw new IllegalArgumentException("year out of range");
        }
        String kind = optionalEnum(args, "kind", KINDS);
        YearResponse y = timelineService.getYear(year, kind == null ? LIMIT : 20, language);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("year", year);
        List<RecommendationResponse> cards = new ArrayList<>();
        if (kind == null || List.of("drama", "movie", "video").contains(kind)) {
            List<VideoSummaryResponse> videos = y.videos().stream()
                    .filter(v -> kind == null || "video".equals(kind) || kind.equalsIgnoreCase(v.type()))
                    .limit(LIMIT).toList();
            summary.put("videos", videos.stream().map(v -> row("videoId", v.contentId(), "title", v.title(),
                    "type", v.type() == null ? null : v.type().toLowerCase())).toList());
            videos.forEach(v -> cards.add(video(v.contentId(), v.type(), v.title(), v.director(), v.posterUrl(), v.genres(), v.description())));
        }
        if (kind == null || "song".equals(kind)) {
            var songs = first(y.songs(), LIMIT);
            summary.put("songs", songs.stream().map(s -> row("songId", s.songId(), "title", s.title(), "artist", s.artistName())).toList());
            songs.forEach(s -> cards.add(song(s)));
        }
        if (kind == null || "artist".equals(kind)) {
            var debuts = first(y.debutArtists(), LIMIT);
            summary.put("debutArtists", debuts.stream().map(a -> row("artistId", a.artistId(), "name", a.name(), "group", a.isGroup())).toList());
            debuts.forEach(a -> cards.add(artist(a)));
        }
        return ToolResult.of(summary, cards);
    }
}
