package com.init.kwave.recommendation.personal;

import com.init.kwave.recommendation.personal.RecommendationWeights.DomainWeights;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

// 취향 비율에 맞춰 후보를 골라 추천 목록을 만든다
public final class RecommendationComposer {

    // 추천 이유: 취향 장르 기반 / 새로운 장르 탐색 / 인기 (찜이 없거나 후보가 모자랄 때)
    public enum Reason { TASTE, EXPLORE, POPULAR }

    // 추천 한 건. genre 는 TASTE 일 때 근거가 된 장르
    public record RecommendedItem(RecommendationCandidate candidate, Reason reason, String genre, double score) {
    }

    private static final Comparator<RecommendationCandidate> BY_POPULARITY =
            Comparator.comparingDouble(RecommendationCandidate::popularity).reversed()
                    .thenComparing(RecommendationCandidate::contentId);

    private RecommendationComposer() {
    }

    // 취향이 비어 있으면(찜 없음) 인기순, 아니면 장르 자리 + 탐색 자리를 채워 비율대로 섞는다
    public static List<RecommendedItem> compose(
            Map<String, Double> taste,
            int favoriteCount,
            List<RecommendationCandidate> candidates,
            DomainWeights weights,
            int listSize
    ) {
        if (taste.isEmpty()) {
            return candidates.stream().sorted(BY_POPULARITY).limit(listSize)
                    .map(c -> new RecommendedItem(c, Reason.POPULAR, null, 0))
                    .toList();
        }

        SlotAllocator.Allocation allocation = SlotAllocator.allocate(taste, favoriteCount, listSize);
        double maxTaste = taste.values().stream().mapToDouble(Double::doubleValue).max().orElse(1);
        Map<Integer, Double> scores = new HashMap<>();
        candidates.forEach(c -> scores.put(c.contentId(), score(c, taste, maxTaste, weights)));
        Comparator<RecommendationCandidate> byScore =
                Comparator.comparing((RecommendationCandidate c) -> scores.get(c.contentId())).reversed()
                        .thenComparing(RecommendationCandidate::contentId);

        Set<Integer> used = new HashSet<>();
        Map<String, List<RecommendedItem>> buckets = new LinkedHashMap<>();

        // 1) 장르 자리: 후보를 자기에게 가장 크게 겹치는 취향 장르에 배정하고, 장르 안에서 점수순으로 채운다
        Set<String> slotGenres = allocation.genreSlots().keySet();
        Map<String, List<RecommendationCandidate>> byGenre = new HashMap<>();
        for (RecommendationCandidate c : candidates) {
            String genre = primaryGenre(c, taste, slotGenres);
            if (genre != null) {
                byGenre.computeIfAbsent(genre, k -> new ArrayList<>()).add(c);
            }
        }
        allocation.genreSlots().forEach((genre, slots) -> {
            List<RecommendedItem> bucket = buckets.computeIfAbsent(genre, k -> new ArrayList<>());
            byGenre.getOrDefault(genre, List.of()).stream().sorted(byScore).limit(slots).forEach(c -> {
                used.add(c.contentId());
                bucket.add(new RecommendedItem(c, Reason.TASTE, genre, scores.get(c.contentId())));
            });
        });

        // 장르 후보가 모자라 빈 자리는 취향이 조금이라도 겹치는 나머지 후보로 점수순 보충
        int tasteSlots = allocation.genreSlots().values().stream().mapToInt(Integer::intValue).sum();
        int filled = buckets.values().stream().mapToInt(List::size).sum();
        if (filled < tasteSlots) {
            candidates.stream()
                    .filter(c -> !used.contains(c.contentId()) && match(c, taste) > 0)
                    .sorted(byScore)
                    .limit(tasteSlots - filled)
                    .forEach(c -> {
                        String genre = primaryGenre(c, taste, taste.keySet());
                        used.add(c.contentId());
                        buckets.computeIfAbsent(genre, k -> new ArrayList<>())
                                .add(new RecommendedItem(c, Reason.TASTE, genre, scores.get(c.contentId())));
                    });
        }

        // 2) 탐색 자리: 취향과 안 겹치는 장르의 인기작. 모자라면 남은 후보의 인기작으로 채운다
        List<RecommendedItem> explore = new ArrayList<>();
        candidates.stream()
                .filter(c -> !used.contains(c.contentId()) && match(c, taste) == 0 && !c.genres().isEmpty())
                .sorted(BY_POPULARITY)
                .limit(allocation.exploreSlots())
                .forEach(c -> {
                    used.add(c.contentId());
                    explore.add(new RecommendedItem(c, Reason.EXPLORE, null, scores.get(c.contentId())));
                });
        candidates.stream()
                .filter(c -> !used.contains(c.contentId()))
                .sorted(BY_POPULARITY)
                .limit(allocation.exploreSlots() - explore.size())
                .forEach(c -> {
                    used.add(c.contentId());
                    explore.add(new RecommendedItem(c, Reason.POPULAR, null, scores.get(c.contentId())));
                });

        List<List<RecommendedItem>> lists = new ArrayList<>(buckets.values());
        lists.add(explore);
        return interleave(lists);
    }

    // 점수 = 취향 일치(가장 큰 취향 장르를 1로 맞춤) + 평점 신뢰도 + 최신성
    static double score(RecommendationCandidate c, Map<String, Double> taste, double maxTaste, DomainWeights w) {
        double tasteMatch = maxTaste > 0 ? match(c, taste) / maxTaste : 0;
        return w.taste() * tasteMatch + w.quality() * c.quality() + w.recency() * c.recency();
    }

    // 후보 장르 비중과 사용자 취향 비율이 겹치는 정도
    static double match(RecommendationCandidate c, Map<String, Double> taste) {
        double sum = 0;
        for (Map.Entry<String, Double> e : c.genres().entrySet()) {
            sum += taste.getOrDefault(e.getKey(), 0.0) * e.getValue();
        }
        return sum;
    }

    // 주어진 장르 중 이 후보와 취향이 가장 크게 겹치는 장르. 없으면 null
    private static String primaryGenre(RecommendationCandidate c, Map<String, Double> taste, Set<String> genres) {
        String best = null;
        double bestValue = 0;
        for (Map.Entry<String, Double> e : c.genres().entrySet()) {
            if (!genres.contains(e.getKey())) {
                continue;
            }
            double value = taste.getOrDefault(e.getKey(), 0.0) * e.getValue();
            if (value > bestValue || (value == bestValue && value > 0 && e.getKey().compareTo(best) < 0)) {
                best = e.getKey();
                bestValue = value;
            }
        }
        return best;
    }

    // 묶음 크기 비율대로 고르게 섞는다 (6:2:2 면 앞 10개 안에서도 6:2:2 에 가깝게). smooth weighted round-robin
    static List<RecommendedItem> interleave(List<List<RecommendedItem>> lists) {
        int n = lists.size();
        int total = lists.stream().mapToInt(List::size).sum();
        int[] current = new int[n];
        int[] next = new int[n];
        List<RecommendedItem> result = new ArrayList<>(total);
        for (int step = 0; step < total; step++) {
            int pick = -1;
            for (int i = 0; i < n; i++) {
                int weight = lists.get(i).size();
                if (weight == 0) {
                    continue;
                }
                current[i] += weight;
                if (pick < 0 || current[i] > current[pick]) {
                    pick = i;
                }
            }
            current[pick] -= total;
            result.add(lists.get(pick).get(next[pick]++));
        }
        return result;
    }

    // 같은 묶음(곡의 가수)이 연달아 오지 않게 하고, 한 페이지에 같은 묶음은 maxPerPage 개까지만 둔다.
    // 조건을 만족하는 후보가 없으면 순서대로 둔다 (목록에서 빠지지는 않음)
    public static List<RecommendedItem> spreadGroups(List<RecommendedItem> items, int pageSize, int maxPerPage) {
        LinkedList<RecommendedItem> queue = new LinkedList<>(items);
        List<RecommendedItem> result = new ArrayList<>(items.size());
        while (!queue.isEmpty()) {
            int pageStart = result.size() / pageSize * pageSize;
            Integer previous = result.isEmpty() ? null : groupOf(result.get(result.size() - 1));
            Map<Integer, Integer> pageCounts = new HashMap<>();
            for (RecommendedItem item : result.subList(pageStart, result.size())) {
                Integer group = groupOf(item);
                if (group != null) {
                    pageCounts.merge(group, 1, Integer::sum);
                }
            }

            RecommendedItem chosen = queue.stream()
                    .filter(item -> {
                        Integer group = groupOf(item);
                        return group == null
                                || (!Objects.equals(group, previous) && pageCounts.getOrDefault(group, 0) < maxPerPage);
                    })
                    .findFirst()
                    .orElse(queue.getFirst());
            queue.remove(chosen);
            result.add(chosen);
        }
        return result;
    }

    private static Integer groupOf(RecommendedItem item) {
        return item.candidate().groupKey();
    }
}
