package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.init.kwave.chat.agent.ChatTool;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.foodscene.dto.FoodVideoResponse;
import com.init.kwave.foodscene.dto.VideoFoodResponse;
import com.init.kwave.foodscene.service.FoodSceneService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

import static com.init.kwave.chat.agent.tool.AgentCards.*;
import static com.init.kwave.chat.agent.tool.ToolArgs.*;

/** 작품 속 음식 장면: 작품 → 나온 음식, 또는 음식 → 그 음식이 나온 작품 */
@Order(7)
@Component
@RequiredArgsConstructor
class FoodScenesTool implements ChatTool {

    static final int MAX_ROWS = 8;
    private final FoodSceneService foodScenes;

    @Override
    public String name() {
        return "get_food_scenes";
    }

    @Override
    public String description() {
        return "Korean food scenes in dramas and movies. Give videoId to list the foods shown in that title, "
                + "or foodId to list the titles where that food appears, with a short scene description.";
    }

    @Override
    public Map<String, Object> parameters() {
        return object(Map.of(
                "videoId", integer("videoId of a drama or movie"),
                "foodId", integer("foodId from search_catalog")));
    }

    @Override
    public ToolResult execute(JsonNode args, String language) {
        Integer videoId = optionalInt(args, "videoId");
        Integer foodId = optionalInt(args, "foodId");
        if (videoId != null) {
            List<VideoFoodResponse> foods = first(foodScenes.foodsOfVideo(videoId, language), MAX_ROWS);
            return ToolResult.of(Map.of("foods", foods.stream().map(f -> row("foodId", f.foodId(), "name", f.name(),
                            "scene", clip(f.scene(), 150))).toList()),
                    foods.stream().map(f -> food(f.foodId(), f.contentId(), f.name(), "", f.imageUrl(), f.scene())).toList());
        }
        if (foodId != null) {
            List<FoodVideoResponse> videos = first(foodScenes.videosOfFood(foodId, language), MAX_ROWS);
            return ToolResult.of(Map.of("titles", videos.stream().map(v -> row("videoId", v.contentId(), "title", v.title(),
                            "type", v.type() == null ? null : v.type().toLowerCase(), "year", v.year(),
                            "scene", clip(v.scene(), 150))).toList()),
                    videos.stream().map(v -> video(v.contentId(), v.type(), v.title(), "", v.posterThumbUrl(), List.of(), v.scene())).toList());
        }
        throw new IllegalArgumentException("videoId or foodId is required");
    }
}
