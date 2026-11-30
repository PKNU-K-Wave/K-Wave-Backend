package com.init.kwave.recommendation.personal;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

// 개인화 추천 대상. 도메인마다 장르 체계가 달라 취향을 따로 계산한다
public enum RecommendationType {
    MOVIE, DRAMA, SONG, ARTIST, FOOD;

    // type 파라미터를 읽는다. 비었거나 허용 밖이면 400
    public static RecommendationType from(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("type 은 필수입니다: " + allowed());
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("type 은 " + allowed() + " 중 하나여야 합니다: " + value);
        }
    }

    private static String allowed() {
        return Arrays.stream(values()).map(t -> t.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", "));
    }
}
