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
import java.util.Map;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class SeasonInfoParser {

    // '시즌 1', 'Season 2', 'season3' 처럼 번호만 있는 기본 시즌 이름
    private static final Pattern GENERIC_SEASON_NAME =
            Pattern.compile("^(시즌|season)\\s*\\d+$", Pattern.CASE_INSENSITIVE);

    // 원본(TMDB 한국어)에 고정 문구로 들어 있는 시즌 이름의 언어별 표기. 작품 고유 부제(보이스 시즌 2: 혐오의 시대 등)는 원문 유지
    private static final Map<String, Map<String, String>> FIXED_SEASON_NAMES = Map.of(
            "리미티드 시리즈", Map.of("en", "Limited Series", "ja", "リミテッドシリーズ", "zh", "限定剧"));

    private final ObjectMapper objectMapper;

    // 저장된 시즌정보 JSON 문자열을 시즌 목록으로 변환한다. 비었거나 깨졌으면 빈 목록을 돌려준다
    public List<SeasonResponse> parse(String seasonInfo, String language) {
        if (seasonInfo == null || seasonInfo.isBlank()) {
            return List.of();
        }
        try {
            return toSeasons(objectMapper.readTree(seasonInfo), language);
        } catch (JsonProcessingException e) {
            log.warn("시즌정보 JSON 파싱 실패: {}", e.getOriginalMessage());
            return List.of();
        }
    }

    private List<SeasonResponse> toSeasons(JsonNode root, String language) {
        List<SeasonResponse> seasons = new ArrayList<>();
        if (!root.isArray()) {
            return seasons;
        }
        for (JsonNode node : root) {
            seasons.add(new SeasonResponse(
                    readInt(node, "no"),
                    specialName(readText(node, "name"), language),
                    readInt(node, "eps"),
                    readDate(node, "air")));
        }
        return seasons;
    }

    // '시즌 1'·'Season 1' 같은 번호뿐인 이름은 null 로 바꿔 프론트가 언어에 맞게 번호로 표시하게 한다.
    // '리미티드 시리즈' 같은 고정 문구는 요청 언어로 바꾼다
    private String specialName(String name, String language) {
        if (name == null || GENERIC_SEASON_NAME.matcher(name.trim()).matches()) {
            return null;
        }
        Map<String, String> fixed = FIXED_SEASON_NAMES.get(name.trim());
        if (fixed != null && fixed.containsKey(language)) {
            return fixed.get(language);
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
