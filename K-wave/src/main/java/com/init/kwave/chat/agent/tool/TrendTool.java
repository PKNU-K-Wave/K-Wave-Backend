package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.init.kwave.chat.agent.ChatTool;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.trend.dto.TrendItemResponse;
import com.init.kwave.trend.dto.TrendsResponse;
import com.init.kwave.trend.service.TrendService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.init.kwave.chat.agent.tool.AgentCards.*;
import static com.init.kwave.chat.agent.tool.ToolArgs.object;

/**
 * 요즘 한국에서 유행하는 것 (K-Trend 아이템: 음식·말·물건 등). 지금 것과 지난 것만 있고, 과거 연도별 유행은 없다.
 * 아이템 설명은 수집·검수된 데이터지만 외부 기사에서 온 것이라 모델에는 짧게만 넘긴다.
 */
@Order(10)
@Component
@RequiredArgsConstructor
class TrendTool implements ChatTool {

    static final int MAX_ITEMS = 20;
    private final TrendService trendService;

    @Override
    public String name() {
        return "get_trend";
    }

    @Override
    public String description() {
        return "Current and recent trends in Korea (foods, slang, products, places) with a short explanation. "
                + "Only recent trends are recorded, not trends of past years.";
    }

    @Override
    public Map<String, Object> parameters() {
        return object(Map.of());
    }

    @Override
    public ToolResult execute(JsonNode args, String language) {
        TrendsResponse trends = trendService.getTrends(language);
        List<Map<String, Object>> rows = Stream.concat(
                        trends.items().stream().map(i -> item(i, "now")),
                        trends.pastItems().stream().map(i -> item(i, "past")))
                .limit(MAX_ITEMS).toList();
        return ToolResult.of(Map.of("trends", rows), List.of());
    }

    private static Map<String, Object> item(TrendItemResponse i, String when) {
        return row("name", i.name(), "nameKo", i.nameKo(), "romanized", i.nameRomanized(),
                "category", i.category() == null ? null : i.category().name(), "when", when,
                "about", clip(i.description(), 200), "example", clip(i.example(), 80));
    }
}
