package com.init.kwave.video.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.video.dto.SeasonResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class SeasonInfoParser {

    private final ObjectMapper objectMapper;

    // 저장된 시즌정보 JSON 문자열을 시즌 목록으로 변환한다. 비었거나 깨졌으면 빈 목록을 돌려준다
    public List<SeasonResponse> parse(String seasonInfo) {
        if (seasonInfo == null || seasonInfo.isBlank()) {
            return List.of();
        }
        try {
            return toSeasons(objectMapper.readTree(seasonInfo));
        } catch (JsonProcessingException e) {
            log.warn("시즌정보 JSON 파싱 실패: {}", e.getOriginalMessage());
            return List.of();
        }
    }

    private List<SeasonResponse> toSeasons(JsonNode root) {
        List<SeasonResponse> seasons = new ArrayList<>();
        if (!root.isArray()) {
            return seasons;
        }
        for (JsonNode node : root) {
            seasons.add(new SeasonResponse(
                    readInt(node, "no"),
                    readText(node, "name"),
                    readInt(node, "eps"),
                    readDate(node, "air")));
        }
        return seasons;
    }

    private Integer readInt(JsonNode node, String field) {
        return node.path(field).isNumber() ? node.get(field).asInt() : null;
    }

    private String readText(JsonNode node, String field) {
        return node.path(field).isTextual() ? node.get(field).asText() : null;
    }

    private LocalDate readDate(JsonNode node, String field) {
        String text = readText(node, field);
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
