package com.init.kwave.recommendation.personal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.init.kwave.recommendation.personal.RecommendationWeights.FEW_FAVORITES_TASTE_SLOT_RATIO;
import static com.init.kwave.recommendation.personal.RecommendationWeights.FEW_FAVORITES_THRESHOLD;
import static com.init.kwave.recommendation.personal.RecommendationWeights.MIN_GENRE_SHARE;
import static com.init.kwave.recommendation.personal.RecommendationWeights.TASTE_SLOT_RATIO;

// 취향 비율대로 추천 자리를 나눈다. 로맨스 75%·공포 25% 면 취향 자리 8개 중 로맨스 6, 공포 2
public final class SlotAllocator {

    // 장르별 자리 수(비율 큰 순)와 탐색 자리 수
    public record Allocation(Map<String, Integer> genreSlots, int exploreSlots) {
    }

    private SlotAllocator() {
    }

    public static Allocation allocate(Map<String, Double> taste, int favoriteCount, int total) {
        if (taste.isEmpty() || total <= 0) {
            return new Allocation(Map.of(), Math.max(0, total));
        }
        double tasteRatio = favoriteCount < FEW_FAVORITES_THRESHOLD ? FEW_FAVORITES_TASTE_SLOT_RATIO : TASTE_SLOT_RATIO;
        int tasteTotal = (int) Math.round(total * tasteRatio);

        Map<String, Double> kept = keepMeaningfulGenres(taste);
        return new Allocation(largestRemainder(kept, tasteTotal), total - tasteTotal);
    }

    // 비율이 너무 작은 장르는 뺀다. 다 빠지면 가장 큰 장르 하나는 남긴다
    private static Map<String, Double> keepMeaningfulGenres(Map<String, Double> taste) {
        Map<String, Double> kept = new LinkedHashMap<>();
        taste.forEach((g, v) -> {
            if (v >= MIN_GENRE_SHARE) {
                kept.put(g, v);
            }
        });
        if (kept.isEmpty()) {
            taste.entrySet().stream().max(Map.Entry.comparingByValue())
                    .ifPresent(e -> kept.put(e.getKey(), e.getValue()));
        }
        return TasteCalculator.normalize(kept);
    }

    // 정수 자리를 비율대로 나눈다. 내림한 뒤 남는 자리는 소수점이 큰 장르부터 하나씩 준다
    private static Map<String, Integer> largestRemainder(Map<String, Double> shares, int slots) {
        List<Map.Entry<String, Double>> ordered = new ArrayList<>(shares.entrySet());
        ordered.sort(Map.Entry.<String, Double>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()));

        Map<String, Integer> result = new LinkedHashMap<>();
        Map<String, Double> remainders = new LinkedHashMap<>();
        int assigned = 0;
        for (Map.Entry<String, Double> e : ordered) {
            double exact = e.getValue() * slots;
            int floor = (int) Math.floor(exact);
            result.put(e.getKey(), floor);
            remainders.put(e.getKey(), exact - floor);
            assigned += floor;
        }

        List<String> byRemainder = new ArrayList<>(remainders.keySet());
        byRemainder.sort(Comparator.comparing((String g) -> remainders.get(g)).reversed()
                .thenComparing(g -> -shares.get(g)));
        for (int i = 0; assigned < slots; i++, assigned++) {
            String genre = byRemainder.get(i % byRemainder.size());
            result.merge(genre, 1, Integer::sum);
        }

        result.values().removeIf(v -> v == 0);
        return result;
    }
}
