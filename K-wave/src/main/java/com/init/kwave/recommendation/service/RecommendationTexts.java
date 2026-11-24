package com.init.kwave.recommendation.service;

import java.util.Locale;
import java.util.Map;

// 추천 카드의 고정 문구(설명·추천 이유·부제목)를 요청 언어로 만든다. 모르는 언어면 영어
final class RecommendationTexts {

    private static final Map<String, String> VIDEO_DESCRIPTION = Map.of(
            "ko", "%s — 취향에 맞춰 K-Video 카탈로그에서 골랐습니다.",
            "en", "%s is selected from the K-Video catalog based on your preferences.",
            "ja", "%sは、あなたの好みに合わせてK-Videoカタログから選ばれました。",
            "zh", "根据你的喜好，从K-Video目录中为你挑选了《%s》。");

    // 첫 %s 는 곡 제목, 둘째는 가수 이름 (언어마다 순서가 달라 인덱스로 지정)
    private static final Map<String, String> SONG_DESCRIPTION = Map.of(
            "ko", "%2$s의 「%1$s」로 K-POP 카탈로그를 둘러보세요.",
            "en", "%1$s connects you with %2$s and the K-POP catalog.",
            "ja", "%2$sの「%1$s」からK-POPカタログを楽しめます。",
            "zh", "通过%2$s的《%1$s》探索K-POP目录。");

    private static final Map<String, String> ARTIST_DESCRIPTION = Map.of(
            "ko", "%s — 취향에 맞춰 K-POP 아티스트 카탈로그에서 골랐습니다.",
            "en", "%s is selected from the K-POP artist catalog based on your preferences.",
            "ja", "%sは、あなたの好みに合わせてK-POPアーティストカタログから選ばれました。",
            "zh", "根据你的喜好，从K-POP艺人目录中为你挑选了%s。");

    private static final Map<String, String> SHARED_ACTORS = Map.of(
            "ko", "함께 출연한 배우: %s",
            "en", "Shares actors: %s",
            "ja", "共演俳優: %s",
            "zh", "共同出演的演员：%s");

    private static final Map<String, String> CONNECTED = Map.of(
            "ko", "연결된 콘텐츠",
            "en", "Connected culture",
            "ja", "関連コンテンツあり",
            "zh", "关联内容");

    private static final Map<String, Map<String, String>> VIDEO_TYPES = Map.of(
            "DRAMA", Map.of("ko", "드라마", "en", "Drama", "ja", "ドラマ", "zh", "电视剧"),
            "MOVIE", Map.of("ko", "영화", "en", "Movie", "ja", "映画", "zh", "电影"));

    private static final Map<String, String> GROUP = Map.of(
            "ko", "K-POP 그룹", "en", "K-POP group", "ja", "K-POPグループ", "zh", "K-POP组合");

    private static final Map<String, String> SOLO = Map.of(
            "ko", "K-POP 아티스트", "en", "K-POP artist", "ja", "K-POPアーティスト", "zh", "K-POP歌手");

    private RecommendationTexts() {
    }

    static String videoDescription(String title, String language) {
        return String.format(pick(VIDEO_DESCRIPTION, language), title);
    }

    static String songDescription(String title, String artistName, String language) {
        return String.format(pick(SONG_DESCRIPTION, language), title, artistName);
    }

    static String artistDescription(String name, String language) {
        return String.format(pick(ARTIST_DESCRIPTION, language), name);
    }

    static String sharedActors(String actorNames, String language) {
        return String.format(pick(SHARED_ACTORS, language), actorNames);
    }

    static String connected(String language) {
        return pick(CONNECTED, language);
    }

    // 영상 종류 이름 (DRAMA → Drama, ドラマ 등). 모르는 종류는 코드를 Title Case 로
    static String videoType(String type, String language) {
        Map<String, String> names = type == null ? null : VIDEO_TYPES.get(type.toUpperCase(Locale.ROOT));
        return names == null ? titleCase(type) : pick(names, language);
    }

    static String artistKind(boolean isGroup, String language) {
        return pick(isGroup ? GROUP : SOLO, language);
    }

    // 고정 영문 태그·종류 표기 (Drama, Movie). 프론트 필터·제외 키로 쓰여 언어와 상관없이 영어
    static String titleCase(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String[] parts = value.trim().replace('_', ' ').toLowerCase(Locale.ROOT).split(" ");
        StringBuilder result = new StringBuilder();
        for (String part : parts) {
            if (part.isBlank()) {
                continue;
            }
            if (!result.isEmpty()) {
                result.append(' ');
            }
            result.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return result.toString();
    }

    private static String pick(Map<String, String> texts, String language) {
        return texts.getOrDefault(language, texts.get("en"));
    }
}
