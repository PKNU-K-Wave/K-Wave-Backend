package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.init.kwave.chat.agent.ChatTool;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.video.dto.FilmographyItemResponse;
import com.init.kwave.video.service.ActorService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

import static com.init.kwave.chat.agent.tool.AgentCards.*;
import static com.init.kwave.chat.agent.tool.ToolArgs.*;

/** 배우 출연작 (최신순, 드라마/영화만 고를 수 있음) */
@Order(4)
@Component
@RequiredArgsConstructor
class ActorWorksTool implements ChatTool {

    static final int MAX_WORKS = 15;
    private final ActorService actorService;

    @Override
    public String name() {
        return "get_actor_works";
    }

    @Override
    public String description() {
        return "Dramas and movies an actor appeared in (newest first) by actorId from find_actor, with the character played. "
                + "actorId is not an artistId: for a singer who also acts, call find_actor with their name first.";
    }

    @Override
    public Map<String, Object> parameters() {
        return object(Map.of(
                "actorId", integer("actorId from find_actor"),
                "videoType", enumOf("Only dramas or only movies", List.of("drama", "movie"))), "actorId");
    }

    @Override
    public ToolResult execute(JsonNode args, String language) {
        String type = optionalEnum(args, "videoType", List.of("drama", "movie"));
        List<FilmographyItemResponse> works = actorService.getFilmography(requiredInt(args, "actorId"), language).stream()
                .filter(w -> type == null || type.equalsIgnoreCase(w.type()))
                .limit(MAX_WORKS).toList();
        return ToolResult.of(
                Map.of("works", works.stream().map(w -> row("videoId", w.contentId(), "title", w.title(),
                        "type", w.type() == null ? null : w.type().toLowerCase(), "year", year(w.releaseDate()),
                        "role", w.characterName())).toList()),
                works.stream().map(w -> video(w.contentId(), w.type(), w.title(), w.characterName(), w.posterUrl(),
                        w.genres(), "")).toList());
    }
}
