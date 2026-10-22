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
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class SeasonInfoParser {

    // '시즌 1', 'Season 2', 'season3' 처럼 번호만 있는 기본 시즌 이름
    private static final Pattern GENERIC_SEASON_NAME =
            Pattern.compile("^(시즌|season)\\s*\\d+$", Pattern.CASE_INSENSITIVE);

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
                    specialName(readText(node, "name")),
                    readInt(node, "eps"),
                    readDate(node, "air")));
        }
        return seasons;
    }

    // '시즌 1'·'Season 1' 같은 번호뿐인 이름은 null 로 바꿔 프론트가 언어에 맞게 번호로 표시하게 한다
    private String specialName(String name) {
        if (name == null || GENERIC_SEASON_NAME.matcher(name.trim()).matches()) {
            return null;
        }
        return name;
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
