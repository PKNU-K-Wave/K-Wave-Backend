package com.init.kwave.recommendation;

import com.init.kwave.recommendation.personal.RecommendationCandidate;
import com.init.kwave.recommendation.personal.RecommendationComposer;
import com.init.kwave.recommendation.personal.RecommendationComposer.Reason;
import com.init.kwave.recommendation.personal.RecommendationComposer.RecommendedItem;
import com.init.kwave.recommendation.personal.RecommendationWeights;
import com.init.kwave.recommendation.personal.SlotAllocator;
import com.init.kwave.recommendation.personal.SlotAllocator.Allocation;
import com.init.kwave.recommendation.personal.TasteCalculator;
import com.init.kwave.recommendation.personal.TasteCalculator.FavoriteGenres;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

// 찜 기반 개인화 추천의 계산 로직 (DB 없이 숫자만)
class PersonalRecommendationLogicTest {

    private static final LocalDateTime BASE = LocalDateTime.of(2026, 1, 1, 0, 0);

    // ---- 취향 계산 ----

    @Test
    void 로맨스_3_공포_1이면_75대_25다() {
        Map<String, Double> taste = TasteCalculator.calculate(favorites("ROMANCE", 3, "HORROR", 1));

        assertThat(taste.get("ROMANCE")).isCloseTo(0.75, within(1e-9));
        assertThat(taste.get("HORROR")).isCloseTo(0.25, within(1e-9));
    }

    @Test
    void 개수가_달라도_비율이_같으면_취향이_같다() {
        // 최근 찜 10개도 같은 비율이 되도록 3:1 패턴을 반복한다
        List<FavoriteGenres> many = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            many.add(favorite(i % 4 == 3 ? "HORROR" : "ROMANCE", i));
        }
        Map<String, Double> manyTaste = TasteCalculator.calculate(many);
        Map<String, Double> fewTaste = TasteCalculator.calculate(favorites("ROMANCE", 3, "HORROR", 1));

        assertThat(manyTaste.get("ROMANCE")).isCloseTo(fewTaste.get("ROMANCE"), within(0.03));
        assertThat(manyTaste.get("HORROR")).isCloseTo(fewTaste.get("HORROR"), within(0.03));
    }

    @Test
    void 최근_찜이_더_크게_반영되지만_오래된_취향도_남는다() {
        List<FavoriteGenres> list = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            list.add(favorite("ROMANCE", i));        // 오래된 찜
            list.add(favorite("HORROR", 100 + i));   // 최근 찜
        }

        Map<String, Double> taste = TasteCalculator.calculate(list);

        // 전체 0.5·0.5, 최근 10개는 공포 1.0 → 공포 0.5*0.7 + 1.0*0.3 = 0.65
        assertThat(taste.get("HORROR")).isCloseTo(0.65, within(1e-9));
        assertThat(taste.get("ROMANCE")).isCloseTo(0.35, within(1e-9));
    }

    @Test
    void 장르가_여러_개면_나눠서_반영한다() {
        Map<String, Double> taste = TasteCalculator.calculate(List.of(
                new FavoriteGenres(RecommendationCandidate.evenGenres(List.of("ROMANCE", "COMEDY")), BASE)));

        assertThat(taste.get("ROMANCE")).isCloseTo(0.5, within(1e-9));
        assertThat(taste.get("COMEDY")).isCloseTo(0.5, within(1e-9));
    }

    @Test
    void 곡은_장르별_점수를_비중으로_쓴다() {
        Map<String, Double> genres = RecommendationCandidate.scoredGenres(
                Map.of("Dance", 0.6, "Hip-Hop", 0.3, "Ballad", 0.1), "Dance");

        assertThat(genres.get("Dance")).isCloseTo(0.6, within(1e-9));
        assertThat(genres.get("Hip-Hop")).isCloseTo(0.3, within(1e-9));
        // 점수가 없으면 대표 장르 하나로 본다
        assertThat(RecommendationCandidate.scoredGenres(null, "Ballad")).containsEntry("Ballad", 1.0);
    }

    @Test
    void 찜이_없으면_취향도_없다() {
        assertThat(TasteCalculator.calculate(List.of())).isEmpty();
    }

    // ---- 자리 나누기 (계획서 예시 A~C) ----

    @Test
    void A_로맨스_30_공포_10이면_로맨스6_공포2_탐색2() {
        Allocation allocation = SlotAllocator.allocate(Map.of("ROMANCE", 0.75, "HORROR", 0.25), 40, 10);

        assertThat(allocation.genreSlots()).containsOnly(Map.entry("ROMANCE", 6), Map.entry("HORROR", 2));
        assertThat(allocation.exploreSlots()).isEqualTo(2);
    }

    @Test
    void B_찜이_5개_미만이면_탐색을_늘린다() {
        Allocation allocation = SlotAllocator.allocate(Map.of("ROMANCE", 0.75, "HORROR", 0.25), 4, 10);

        assertThat(allocation.genreSlots()).containsEntry("ROMANCE", 4).containsEntry("HORROR", 1);
        assertThat(allocation.exploreSlots()).isEqualTo(5);
    }

    @Test
    void C_액션_5_SF_5면_4대_4() {
        Allocation allocation = SlotAllocator.allocate(Map.of("ACTION", 0.5, "SF", 0.5), 10, 10);

        assertThat(allocation.genreSlots()).containsEntry("ACTION", 4).containsEntry("SF", 4);
        assertThat(allocation.exploreSlots()).isEqualTo(2);
    }

    @Test
    void 비율_5퍼센트_미만_장르는_자리를_받지_않는다() {
        Allocation allocation = SlotAllocator.allocate(
                Map.of("ROMANCE", 0.6, "HORROR", 0.37, "WAR", 0.03), 20, 10);

        assertThat(allocation.genreSlots()).doesNotContainKey("WAR");
        assertThat(allocation.genreSlots().values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(8);
    }

    @Test
    void 장르_폭이_넓으면_비율이_큰_장르부터_자리를_받는다() {
        Map<String, Double> taste = new java.util.LinkedHashMap<>();
        for (int i = 0; i < 10; i++) {
            taste.put("G" + i, 0.1);
        }
        taste.put("G0", 0.19);
        taste.put("G9", 0.01);

        Allocation allocation = SlotAllocator.allocate(taste, 30, 10);

        assertThat(allocation.genreSlots().values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(8);
        assertThat(allocation.genreSlots()).containsKey("G0").doesNotContainKey("G9");
    }

    // ---- 목록 조합 ----

    @Test
    void 비율대로_채우고_탐색_자리는_취향과_다른_장르로_채운다() {
        List<RecommendationCandidate> candidates = new ArrayList<>();
        candidates.addAll(candidates("ROMANCE", 1, 20));
        candidates.addAll(candidates("HORROR", 100, 20));
        candidates.addAll(candidates("ACTION", 200, 20));

        List<RecommendedItem> items = RecommendationComposer.compose(
                Map.of("ROMANCE", 0.75, "HORROR", 0.25), 40, candidates, RecommendationWeights.VIDEO, 10);

        Map<String, Long> byGenre = items.stream()
                .filter(i -> i.reason() == Reason.TASTE)
                .collect(Collectors.groupingBy(RecommendedItem::genre, Collectors.counting()));
        assertThat(byGenre).containsEntry("ROMANCE", 6L).containsEntry("HORROR", 2L);
        assertThat(items).filteredOn(i -> i.reason() == Reason.EXPLORE).hasSize(2)
                .allMatch(i -> i.candidate().genres().containsKey("ACTION"));
    }

    @Test
    void 섞인_목록은_앞부분에서도_비율을_지킨다() {
        List<RecommendationCandidate> candidates = new ArrayList<>();
        candidates.addAll(candidates("ROMANCE", 1, 200));
        candidates.addAll(candidates("HORROR", 1000, 200));
        candidates.addAll(candidates("ACTION", 2000, 200));

        List<RecommendedItem> items = RecommendationComposer.compose(
                Map.of("ROMANCE", 0.75, "HORROR", 0.25), 40, candidates, RecommendationWeights.VIDEO, 100);

        List<RecommendedItem> firstPage = items.subList(0, 10);
        assertThat(firstPage).filteredOn(i -> "ROMANCE".equals(i.genre())).hasSize(6);
        assertThat(firstPage).filteredOn(i -> "HORROR".equals(i.genre())).hasSize(2);
        assertThat(firstPage).filteredOn(i -> i.reason() == Reason.EXPLORE).hasSize(2);
    }

    @Test
    void 장르_후보가_모자라도_앞_페이지의_취향_탐색_비율은_유지한다() {
        // 취향 자리는 80개인데 로맨스 후보는 14개뿐
        List<RecommendationCandidate> candidates = new ArrayList<>();
        candidates.addAll(candidates("ROMANCE", 1, 14));
        candidates.addAll(candidates("ACTION", 100, 50));

        List<RecommendedItem> items = RecommendationComposer.compose(
                Map.of("ROMANCE", 1.0), 40, candidates, RecommendationWeights.VIDEO, 100);

        List<RecommendedItem> firstPage = items.subList(0, 10);
        assertThat(firstPage).filteredOn(i -> i.reason() == Reason.TASTE).hasSize(8);
        assertThat(items).filteredOn(i -> i.reason() == Reason.TASTE).hasSize(14);
    }

    @Test
    void 거의_모두가_가진_장르로_몰리지_않고_작은_장르도_자리를_채운다() {
        // 아티스트처럼 모두 K-Pop 을 갖고 있어도 Dance 자리는 Dance 아티스트로 채운다
        List<RecommendationCandidate> candidates = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            candidates.add(new RecommendationCandidate(i, RecommendationCandidate.evenGenres(List.of("K-Pop", "Hip-Hop")),
                    0, 0.5, 0.5, null));
            candidates.add(new RecommendationCandidate(100 + i, RecommendationCandidate.evenGenres(List.of("K-Pop", "Dance")),
                    0, 0.5, 0.5, null));
        }

        List<RecommendedItem> items = RecommendationComposer.compose(
                Map.of("K-Pop", 0.5, "Dance", 0.5), 10, candidates, RecommendationWeights.MUSIC, 10);

        assertThat(items).filteredOn(i -> "Dance".equals(i.genre())).hasSize(4)
                .allMatch(i -> i.candidate().genres().containsKey("Dance"));
    }

    @Test
    void 곡은_대표_장르가_취향_밖이면_탐색_자리에_들어간다() {
        // 곡은 모든 장르에 조금씩 점수가 있어도, 대표 장르(Rock)가 취향 밖이면 탐색 후보다
        List<RecommendationCandidate> candidates = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            candidates.add(new RecommendationCandidate(i, Map.of("Ballad", 0.8, "Rock", 0.2), 0, 0.5, 0.5, null));
            candidates.add(new RecommendationCandidate(100 + i, Map.of("Rock", 0.8, "Ballad", 0.2), 0, 0.5, 0.5, null));
        }

        List<RecommendedItem> items = RecommendationComposer.compose(
                Map.of("Ballad", 1.0), 10, candidates, RecommendationWeights.MUSIC, 10);

        assertThat(items).filteredOn(i -> i.reason() == Reason.EXPLORE).hasSize(2)
                .allMatch(i -> i.candidate().contentId() >= 100);
    }

    @Test
    void D_찜이_없으면_인기순이다() {
        List<RecommendationCandidate> candidates = List.of(
                candidate(1, "ROMANCE", 0.2, null),
                candidate(2, "HORROR", 0.9, null),
                candidate(3, "ACTION", 0.5, null));

        List<RecommendedItem> items = RecommendationComposer.compose(
                Map.of(), 0, candidates, RecommendationWeights.VIDEO, 10);

        assertThat(items).extracting(i -> i.candidate().contentId()).containsExactly(2, 3, 1);
        assertThat(items).allMatch(i -> i.reason() == Reason.POPULAR);
    }

    @Test
    void 인기_제외_후보는_인기순과_탐색_자리에_들어가지_않는다() {
        // 다큐멘터리처럼 인기 값이 음수인 후보
        List<RecommendationCandidate> candidates = new ArrayList<>(candidates("ROMANCE", 1, 20));
        candidates.add(candidate(500, "DOCUMENTARY", -1, null));
        candidates.add(candidate(501, "ACTION", 0.1, null));

        List<RecommendedItem> noFavorites = RecommendationComposer.compose(
                Map.of(), 0, candidates, RecommendationWeights.VIDEO, 100);
        List<RecommendedItem> withTaste = RecommendationComposer.compose(
                Map.of("ROMANCE", 1.0), 10, candidates, RecommendationWeights.VIDEO, 10);

        assertThat(noFavorites).extracting(i -> i.candidate().contentId()).doesNotContain(500);
        assertThat(withTaste).extracting(i -> i.candidate().contentId()).doesNotContain(500).contains(501);
    }

    @Test
    void 후보가_모자라면_있는_만큼만_돌려준다() {
        List<RecommendedItem> items = RecommendationComposer.compose(
                Map.of("ROMANCE", 1.0), 10, candidates("ROMANCE", 1, 3), RecommendationWeights.VIDEO, 10);

        assertThat(items).hasSize(3);
    }

    // ---- 같은 가수 연속 방지 ----

    @Test
    void 같은_가수가_연달아_오지_않고_한_페이지에_최대_2곡이다() {
        // 가수 1 의 곡 6개가 앞에 몰려 있고, 가수 2~5 의 곡이 뒤에 있다
        List<RecommendedItem> items = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            items.add(item(i, 1));
        }
        for (int i = 0; i < 8; i++) {
            items.add(item(100 + i, 2 + i % 4));
        }

        List<RecommendedItem> spread = RecommendationComposer.spreadGroups(items, 5, 2);

        assertThat(spread).hasSize(items.size());
        for (int i = 1; i < 10; i++) {
            assertThat(spread.get(i).candidate().groupKey())
                    .isNotEqualTo(spread.get(i - 1).candidate().groupKey());
        }
        for (int page = 0; page < 2; page++) {
            Map<Integer, Long> counts = spread.subList(page * 5, page * 5 + 5).stream()
                    .map(i -> i.candidate().groupKey())
                    .filter(Objects::nonNull)
                    .collect(Collectors.groupingBy(g -> g, Collectors.counting()));
            assertThat(counts.values()).allMatch(c -> c <= 2);
        }
    }

    // ---- helpers ----

    private static List<FavoriteGenres> favorites(String a, int aCount, String b, int bCount) {
        List<FavoriteGenres> list = new ArrayList<>();
        for (int i = 0; i < aCount; i++) {
            list.add(favorite(a, i));
        }
        for (int i = 0; i < bCount; i++) {
            list.add(favorite(b, aCount + i));
        }
        return list;
    }

    private static FavoriteGenres favorite(String genre, int minutes) {
        return new FavoriteGenres(Map.of(genre, 1.0), BASE.plusMinutes(minutes));
    }

    private static List<RecommendationCandidate> candidates(String genre, int startId, int count) {
        List<RecommendationCandidate> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(candidate(startId + i, genre, 1.0 - i * 0.001, null));
        }
        return list;
    }

    private static RecommendationCandidate candidate(int id, String genre, double popularity, Integer group) {
        return new RecommendationCandidate(id, Map.of(genre, 1.0), 0.5, 0.5, popularity, group);
    }

    private static RecommendedItem item(int id, Integer artist) {
        return new RecommendedItem(candidate(id, "Dance", 0, artist), Reason.TASTE, "Dance", 0);
    }
}
