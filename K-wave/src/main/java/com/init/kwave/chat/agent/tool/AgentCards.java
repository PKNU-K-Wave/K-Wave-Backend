package com.init.kwave.chat.agent.tool;

import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.food.dto.RecipeSummaryResponse;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.search.dto.SearchResultResponse;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.video.dto.OstResponse;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * 도구 결과용 카드와 요약 값 만들기.
 * 카드 ID 규칙은 기존 챗봇과 같다: video-{contentId}, song-{songId}, artist-{artistId}, food-{foodId}, food-recipe-{recipeId}
 */
final class AgentCards {

    private AgentCards() {
    }

    static RecommendationResponse video(Integer contentId, String type, String title, String subtitle, String posterUrl,
                                        List<String> genres, String description) {
        return new RecommendationResponse("video-" + contentId, lower(type, "video"), contentId, contentId,
                text(title), text(subtitle), posterUrl, genres == null ? List.of() : genres, clip(description, 280), 1, List.of());
    }

    static RecommendationResponse song(SongResponse s) {
        return new RecommendationResponse("song-" + s.songId(), "song", s.songId(), s.contentId(), text(s.title()),
                text(s.artistName()), s.albumImgUrl(),
                Arrays.stream(new String[]{s.genreMain(), s.moodMain()}).filter(Objects::nonNull).toList(), "", 1, List.of());
    }

    static RecommendationResponse ost(OstResponse o) {
        return new RecommendationResponse("song-" + o.songId(), "song", o.songId(), o.contentId(), text(o.title()),
                text(o.artistName()), o.albumImgUrl(), List.of("OST"), "", 1, List.of());
    }

    static RecommendationResponse artist(ArtistResponse a) {
        String subtitle = String.join(" · ", Arrays.stream(new String[]{a.generationName(), a.agency()})
                .filter(v -> v != null && !v.isBlank()).toList());
        return new RecommendationResponse("artist-" + a.artistId(), "idol", a.artistId(), a.contentId(), text(a.name()),
                subtitle, a.repImgUrl(), List.of(), clip(a.description(), 280), 1, List.of());
    }

    static RecommendationResponse food(Integer foodId, Integer contentId, String name, String subtitle, String imageUrl, String description) {
        return new RecommendationResponse("food-" + foodId, "food", foodId, contentId, text(name), text(subtitle), imageUrl,
                List.of(), clip(description, 280), 1, List.of());
    }

    static RecommendationResponse recipe(RecipeSummaryResponse r) {
        return new RecommendationResponse("food-recipe-" + r.recipeId(), "recipe", r.recipeId(), r.foodId(), text(r.name()),
                "Recipe", r.imageUrl(), List.of("Recipe"), "", 1, List.of());
    }

    /** 통합 검색 결과 한 줄을 카드로. 결과 종류: ARTIST, SONG, VIDEO, FOOD */
    static RecommendationResponse search(SearchResultResponse r) {
        return switch (Objects.toString(r.resultType(), "")) {
            case "ARTIST" -> new RecommendationResponse("artist-" + r.domainId(), "idol", r.domainId(), r.contentId(),
                    text(r.title()), text(r.subtitle()), r.imageUrl(), List.of(), "", 1, List.of());
            case "SONG" -> new RecommendationResponse("song-" + r.domainId(), "song", r.domainId(), r.contentId(),
                    text(r.title()), text(r.subtitle()), r.imageUrl(), List.of(), "", 1, List.of());
            case "FOOD" -> food(r.domainId(), r.contentId(), r.title(), r.subtitle(), r.imageUrl(), "");
            default -> video(r.contentId(), "DRAMA".equals(r.subtype()) ? "drama" : "movie", r.title(), r.subtitle(),
                    r.imageUrl(), List.of(), "");
        };
    }

    /** 검색 결과 종류 → 도구에서 쓰는 이름 (video, song, artist, food) */
    static String kind(SearchResultResponse r) {
        return switch (Objects.toString(r.resultType(), "")) {
            case "ARTIST" -> "artist";
            case "SONG" -> "song";
            case "FOOD" -> "food";
            default -> "video";
        };
    }

    /** 검색 결과의 ID: 영상은 contentId(=videoId), 나머지는 각 도메인 ID */
    static Integer id(SearchResultResponse r) {
        return "VIDEO".equals(r.resultType()) ? r.contentId() : r.domainId();
    }

    static Integer year(LocalDate date) {
        return date == null ? null : date.getYear();
    }

    /** null 값은 빼고 넣는 순서를 지키는 요약 한 줄 */
    static Map<String, Object> row(Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            Object value = keyValues[i + 1];
            if (value == null || value instanceof String s && s.isBlank() || value instanceof List<?> l && l.isEmpty()) {
                continue;
            }
            row.put((String) keyValues[i], value);
        }
        return row;
    }

    static String clip(String value, int points) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.codePointCount(0, trimmed.length()) <= points ? trimmed
                : trimmed.substring(0, trimmed.offsetByCodePoints(0, points)) + "…";
    }

    static <T> List<T> first(List<T> values, int limit) {
        return values == null ? List.of() : values.stream().limit(limit).toList();
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static String lower(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.toLowerCase(Locale.ROOT);
    }
}
