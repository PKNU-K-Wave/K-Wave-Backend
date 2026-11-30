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
    // FROM_VIDEO(찜한 작품에 나온 음식) / FROM_FOOD(찜한 음식이 나온 작품)는 작품 속 음식 연결로 목록 앞에 붙인다 (#127)
    public enum Reason { TASTE, EXPLORE, POPULAR, FROM_VIDEO, FROM_FOOD }

    // 추천 한 건. genre 는 TASTE 일 때 근거가 된 장르
    public record RecommendedItem(RecommendationCandidate candidate, Reason reason, String genre, double score) {
    }

    private static final double MAJOR_GENRE_RATIO = 0.5;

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
            return candidates.stream().filter(RecommendationComposer::popularEligible).sorted(BY_POPULARITY).limit(listSize)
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

        Map<Integer, Set<String>> majors = new HashMap<>();
        candidates.forEach(c -> majors.put(c.contentId(), majorGenres(c)));

        Set<Integer> used = new HashSet<>();
        Map<String, List<RecommendedItem>> buckets = new LinkedHashMap<>();

        // 1) 장르 자리: 비율 큰 장르부터, 그 장르를 주 장르로 가진 후보 중 점수순으로 채운다.
        // (가장 크게 겹치는 장르 하나에만 배정하면 거의 모두가 가진 장르(K-Pop 등)로 몰려 작은 장르가 비어 버린다)
        Set<String> slotGenres = allocation.genreSlots().keySet();
        allocation.genreSlots().forEach((genre, slots) -> {
            List<RecommendedItem> bucket = new ArrayList<>();
            candidates.stream()
                    .filter(c -> !used.contains(c.contentId()) && majors.get(c.contentId()).contains(genre))
                    .sorted(byScore)
                    .limit(slots)
                    .forEach(c -> {
                        used.add(c.contentId());
                        bucket.add(new RecommendedItem(c, Reason.TASTE, genre, scores.get(c.contentId())));
                    });
            buckets.put(genre, bucket);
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

        // 2) 탐색 자리: 주 장르가 취향 장르와 하나도 안 겹치는 후보의 인기작. 모자라면 남은 후보의 인기작으로 채운다
        List<RecommendedItem> explore = new ArrayList<>();
        candidates.stream()
                .filter(c -> !used.contains(c.contentId()) && popularEligible(c) && !c.genres().isEmpty()
                        && majors.get(c.contentId()).stream().noneMatch(slotGenres::contains))
                .sorted(BY_POPULARITY)
                .limit(allocation.exploreSlots())
                .forEach(c -> {
                    used.add(c.contentId());
                    explore.add(new RecommendedItem(c, Reason.EXPLORE, null, scores.get(c.contentId())));
                });
        candidates.stream()
                .filter(c -> !used.contains(c.contentId()) && popularEligible(c))
                .sorted(BY_POPULARITY)
                .limit(allocation.exploreSlots() - explore.size())
                .forEach(c -> {
                    used.add(c.contentId());
                    explore.add(new RecommendedItem(c, Reason.POPULAR, null, scores.get(c.contentId())));
                });

        // 섞을 때는 목표 자리 수를 비율로 쓴다 (보충으로 목표보다 많이 찬 장르는 실제 개수).
        // 후보가 적은 장르가 있어도 앞 페이지의 취향:탐색 비율이 무너지지 않게 하려는 것
        List<List<RecommendedItem>> lists = new ArrayList<>();
        List<Integer> targets = new ArrayList<>();
        buckets.forEach((genre, bucket) -> {
            lists.add(bucket);
            targets.add(Math.max(allocation.genreSlots().getOrDefault(genre, 0), bucket.size()));
        });
        lists.add(explore);
        targets.add(allocation.exploreSlots());
        return interleave(lists, targets);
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

    // 인기 값이 음수인 후보(영상의 다큐멘터리 등)는 인기순·탐색 자리에 넣지 않는다
    private static boolean popularEligible(RecommendationCandidate c) {
        return c.popularity() >= 0;
    }

    // 후보의 주 장르: 가장 큰 비중의 절반 이상인 장르들. 곡은 대표 장르 근처만, 영상·아티스트는 붙은 장르 전부
    static Set<String> majorGenres(RecommendationCandidate c) {
        double max = c.genres().values().stream().mapToDouble(Double::doubleValue).max().orElse(0);
        Set<String> majors = new HashSet<>();
        c.genres().forEach((genre, weight) -> {
            if (max > 0 && weight >= max * MAJOR_GENRE_RATIO) {
                majors.add(genre);
            }
        });
        return majors;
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

    // 목표 비율대로 고르게 섞는다 (6:2:2 면 앞 10개 안에서도 6:2:2 에 가깝게). smooth weighted round-robin.
    // 다 쓴 묶음은 빠지고 남은 묶음끼리 비율을 유지한다
    static List<RecommendedItem> interleave(List<List<RecommendedItem>> lists, List<Integer> targets) {
        int n = lists.size();
        int size = lists.stream().mapToInt(List::size).sum();
        int[] current = new int[n];
        int[] next = new int[n];
        List<RecommendedItem> result = new ArrayList<>(size);
        while (result.size() < size) {
            int pick = -1;
            int activeTotal = 0;
            for (int i = 0; i < n; i++) {
                int weight = targets.get(i);
                if (next[i] >= lists.get(i).size() || weight <= 0) {
                    continue;
                }
                current[i] += weight;
                activeTotal += weight;
                if (pick < 0 || current[i] > current[pick]) {
                    pick = i;
                }
            }
            if (pick < 0) {
                break;
            }
            current[pick] -= activeTotal;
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
