package com.init.kwave.recommendation.personal;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.init.kwave.recommendation.personal.RecommendationWeights.LONG_TERM_SHARE;
import static com.init.kwave.recommendation.personal.RecommendationWeights.RECENT_FAVORITE_COUNT;
import static com.init.kwave.recommendation.personal.RecommendationWeights.RECENT_SHARE;

// 찜 목록으로 사용자의 장르 취향 비율을 계산한다 (합이 1, 비율 큰 순)
public final class TasteCalculator {

    // 찜 하나: 그 콘텐츠의 장르 비중과 찜한 시각
    public record FavoriteGenres(Map<String, Double> genres, LocalDateTime favoritedAt) {
    }

    private TasteCalculator() {
    }

    // 전체 찜 기준 취향과 최근 찜 기준 취향을 섞는다. 오래된 취향도 남고, 최근 취향이 더 반영된다
    public static Map<String, Double> calculate(List<FavoriteGenres> favorites) {
        List<FavoriteGenres> newestFirst = favorites.stream()
                .filter(f -> f.genres() != null && !f.genres().isEmpty())
                .sorted(Comparator.comparing(FavoriteGenres::favoritedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        if (newestFirst.isEmpty()) {
            return Map.of();
        }

        Map<String, Double> longTerm = normalize(accumulate(newestFirst));
        Map<String, Double> recent = normalize(accumulate(
                newestFirst.subList(0, Math.min(RECENT_FAVORITE_COUNT, newestFirst.size()))));

        Map<String, Double> blended = new HashMap<>();
        longTerm.forEach((g, v) -> blended.merge(g, v * LONG_TERM_SHARE, Double::sum));
        recent.forEach((g, v) -> blended.merge(g, v * RECENT_SHARE, Double::sum));
        return sortedDesc(normalize(blended));
    }

    // 찜마다 1점을 장르 비중대로 나눠 더한다
    private static Map<String, Double> accumulate(List<FavoriteGenres> favorites) {
        Map<String, Double> sum = new HashMap<>();
        for (FavoriteGenres favorite : favorites) {
            normalize(favorite.genres()).forEach((g, v) -> sum.merge(g, v, Double::sum));
        }
        return sum;
    }

    static Map<String, Double> normalize(Map<String, Double> values) {
        double total = values.values().stream().mapToDouble(Double::doubleValue).sum();
        Map<String, Double> normalized = new HashMap<>();
        if (total <= 0) {
            return normalized;
        }
        values.forEach((g, v) -> normalized.put(g, v / total));
        return normalized;
    }

    private static Map<String, Double> sortedDesc(Map<String, Double> values) {
        Map<String, Double> sorted = new LinkedHashMap<>();
        values.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }
}
