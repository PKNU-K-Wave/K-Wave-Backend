package com.init.kwave.video.controller;

import com.init.kwave.common.util.SupportedLanguage;
import org.springframework.data.domain.Sort;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

// 영상·배우 API 가 받는 type·lang·sort·direction 값을 허용 목록으로 검증하고 정규화한다 (허용 밖이면 400)
public final class VideoRequestParams {

    public static final String DEFAULT_LANGUAGE = "en";
    public static final String DEFAULT_SORT = "voteAverage";

    private static final Set<String> TYPES = Set.of("MOVIE", "DRAMA");
    // 대소문자를 무시하고 받은 정렬 이름을 실제 필드 이름으로 바꾼다
    private static final Map<String, String> SORTS = Map.of(
            "voteaverage", "voteAverage",
            "votecount", "voteCount",
            "releasedate", "releaseDate");

    private VideoRequestParams() {
    }

    // type 을 대문자로 바꿔 돌려준다. 비어 있으면 null(전체), 허용 밖이면 400
    public static String type(String type) {
        if (type == null || type.isBlank()) {
            return null;
        }
        String normalized = type.trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(normalized)) {
            throw new IllegalArgumentException("type 은 MOVIE 또는 DRAMA 여야 합니다: " + type);
        }
        return normalized;
    }

    // lang 을 소문자로 바꿔 돌려준다. 비어 있으면 기본 언어, 허용 밖이면 400
    public static String language(String lang) {
        return SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE);
    }

    // sort·direction 으로 정렬을 만든다. 같은 값끼리는 contentId 로 순서를 고정한다
    public static Sort sort(String sort, String direction) {
        String key = sort == null || sort.isBlank() ? DEFAULT_SORT : sort.trim();
        String property = SORTS.get(key.toLowerCase(Locale.ROOT));
        if (property == null) {
            throw new IllegalArgumentException("sort 는 voteAverage, voteCount, releaseDate 중 하나여야 합니다: " + sort);
        }
        return Sort.by(direction(direction), property).and(Sort.by("contentId"));
    }

    private static Sort.Direction direction(String direction) {
        if (direction == null || direction.isBlank()) {
            return Sort.Direction.DESC;
        }
        return switch (direction.trim().toLowerCase(Locale.ROOT)) {
            case "asc" -> Sort.Direction.ASC;
            case "desc" -> Sort.Direction.DESC;
            default -> throw new IllegalArgumentException("direction 은 asc 또는 desc 여야 합니다: " + direction);
        };
    }
}
