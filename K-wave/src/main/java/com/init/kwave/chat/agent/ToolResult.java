package com.init.kwave.chat.agent;

import com.init.kwave.recommendation.dto.RecommendationResponse;

import java.util.List;
import java.util.Map;

/**
 * 도구 실행 결과.
 * summary 는 AI 에게 보내는 짧은 데이터 (ID·제목·연도 등 필요한 칸만 — 토큰 절약),
 * cards 는 AI 에게 보내지 않고 답변 카드 후보로만 쓴다 (사진 주소 등 화면용 데이터).
 */
public record ToolResult(Map<String, Object> summary, List<RecommendationResponse> cards, boolean pinFirst) {

    public ToolResult(Map<String, Object> summary, List<RecommendationResponse> cards) {
        this(summary, cards, false);
    }

    public ToolResult {
        summary = summary == null ? Map.of() : summary;
        cards = cards == null ? List.of() : List.copyOf(cards);
    }

    public static ToolResult of(Map<String, Object> summary, List<RecommendationResponse> cards) {
        return new ToolResult(summary, cards);
    }

    /**
     * 상세 도구(작품·곡·아티스트·레시피) 결과. 첫 카드가 그 도구의 주인공이라, 이 도구가 마지막으로 카드를 준 도구면
     * 답에 제목이 안 나와도(모델이 번역·요약한 경우) 첫 카드를 보여 준다
     */
    public static ToolResult detail(Map<String, Object> summary, List<RecommendationResponse> cards) {
        return new ToolResult(summary, cards, true);
    }

    public static ToolResult error(String message) {
        return new ToolResult(Map.of("error", message), List.of());
    }

    public boolean isError() {
        return summary.containsKey("error");
    }
}
