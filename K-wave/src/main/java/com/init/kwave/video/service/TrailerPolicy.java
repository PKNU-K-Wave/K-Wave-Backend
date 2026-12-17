package com.init.kwave.video.service;

import java.util.Set;
import java.util.regex.Pattern;

// 예고편으로 받아들이는 유튜브 번호·종류 규칙. 여기 맞지 않는 줄은 사이트에 들어가지 않는다
public final class TrailerPolicy {

    static final Set<String> ALLOWED_KINDS = Set.of("Trailer", "Teaser");
    static final int MAX_NAME_LENGTH = 300;
    static final int MAX_LANGUAGE_LENGTH = 5;
    private static final Pattern YOUTUBE_KEY = Pattern.compile("[A-Za-z0-9_-]{11}");

    private TrailerPolicy() {
    }

    // 유튜브 영상 번호 11자이고, 종류가 Trailer·Teaser 이고, 언어가 없거나 5자 이하인지
    public static boolean isAllowed(String youtubeKey, String kind, String language) {
        if (youtubeKey == null || !YOUTUBE_KEY.matcher(youtubeKey).matches()) {
            return false;
        }
        return kind != null && ALLOWED_KINDS.contains(kind) && (language == null || language.length() <= MAX_LANGUAGE_LENGTH);
    }

    // 영상 이름을 저장 길이에 맞게 자른다 (없으면 null)
    public static String trimName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String trimmed = name.trim();
        return trimmed.length() > MAX_NAME_LENGTH ? trimmed.substring(0, MAX_NAME_LENGTH) : trimmed;
    }
}
