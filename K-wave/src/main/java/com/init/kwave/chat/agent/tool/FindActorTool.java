package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.init.kwave.chat.agent.ChatTool;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.video.dto.ActorSearchResponse;
import com.init.kwave.video.service.ActorService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

import static com.init.kwave.chat.agent.tool.AgentCards.row;
import static com.init.kwave.chat.agent.tool.ToolArgs.*;

/** 배우 이름(한·영·중·일, 표기 변형 허용)으로 배우 찾기 (#143 searchByName) */
@Order(3)
@Component
@RequiredArgsConstructor
class FindActorTool implements ChatTool {

    private final ActorService actorService;

    @Override
    public String name() {
        return "find_actor";
    }

    @Override
    public String description() {
        return "Find an actor or actress by name in any language (Korean, English, Japanese, Chinese). "
                + "Returns actorId candidates, most prolific first. Then use get_actor_works. "
                + "Actors only, not directors: for a director's other films, find one film they directed with search_catalog "
                + "and read directorOtherWorks from get_video.";
    }

    @Override
    public Map<String, Object> parameters() {
        return object(Map.of("name", string("Actor name as the user wrote it")), "name");
    }

    @Override
    public ToolResult execute(JsonNode args, String language) {
        List<ActorSearchResponse> found = actorService.searchByName(requiredText(args, "name"), language, 5);
        return ToolResult.of(Map.of("actors", found.stream().map(a -> row("actorId", a.actorId(), "name", a.name(),
                "nameKo", a.nameKo(), "works", a.filmographyCount())).toList()), List.of());
    }
}
