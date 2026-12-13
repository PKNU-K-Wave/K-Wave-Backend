package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.init.kwave.chat.agent.ChatTool;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.video.dto.VideoResponse;
import com.init.kwave.video.service.VideoService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.init.kwave.chat.agent.tool.AgentCards.*;
import static com.init.kwave.chat.agent.tool.ToolArgs.*;

/** 작품 상세: 기본 정보·출연진·명대사·문화 배경·OST·작품 속 음식·연관 작품을 한 번에 (왕복 줄이기) */
@Order(2)
@Component
@RequiredArgsConstructor
class GetVideoTool implements ChatTool {

    private final VideoService videoService;

    @Override
    public String name() {
        return "get_video";
    }

    @Override
    public String description() {
        return "Details of one drama or movie by videoId: year, director, genres, main cast, plot, cultural background, "
                + "famous lines, OST songs, Korean foods shown in it, and related titles (same director, co-stars).";
    }

    @Override
    public Map<String, Object> parameters() {
        return object(Map.of("videoId", integer("videoId from search_catalog, find_actor or get_actor_works")), "videoId");
    }

    @Override
    public ToolResult execute(JsonNode args, String language) {
        VideoResponse v = videoService.getVideo(requiredInt(args, "videoId"), language);
        Map<String, Object> summary = row(
                "videoId", v.contentId(), "title", v.title(), "type", v.type() == null ? null : v.type().toLowerCase(Locale.ROOT),
                "year", year(v.releaseDate()), "director", v.director(), "genres", first(v.genres(), 4),
                "episodes", v.totalEpisodes(),
                "cast", first(v.actors(), 6).stream().map(a -> row("actorId", a.actorId(), "name", a.name(),
                        "role", a.characterName())).toList(),
                "plot", clip(v.description(), 300),
                "culturalBackground", clip(v.culturalBackground(), 400),
                "famousLines", first(v.famousLines(), 3).stream().map(l -> clip(l.lineText(), 160)).toList(),
                "ostCount", v.ostCount() > 0 ? v.ostCount() : null,
                "osts", first(v.osts(), 6).stream().map(o -> row("songId", o.songId(), "title", o.title(),
                        "artist", o.artistName(), "artistId", o.artistId())).toList(),
                "foods", first(v.foods(), 5).stream().map(f -> row("foodId", f.foodId(), "name", f.name(),
                        "scene", clip(f.scene(), 100))).toList(),
                "related", first(v.relatedContents(), 5).stream().map(r -> row("videoId", r.contentId(), "title", r.title(),
                        "relation", r.relationType())).toList());
        List<RecommendationResponse> cards = new ArrayList<>();
        cards.add(video(v.contentId(), v.type(), v.title(), v.director(), v.posterUrl(), v.genres(), v.description()));
        first(v.osts(), 6).forEach(o -> cards.add(ost(o)));
        first(v.foods(), 5).forEach(f -> cards.add(food(f.foodId(), f.contentId(), f.name(), v.title(), f.imageUrl(), f.scene())));
        first(v.relatedContents(), 5).forEach(r -> cards.add(video(r.contentId(), r.type(), r.title(), r.relationType(),
                r.posterUrl(), List.of(), "")));
        return ToolResult.detail(summary, cards);
    }
}
