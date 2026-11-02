package com.init.kwave.recommendation.personal;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 추천 후보 하나. 도메인(영상·곡·아티스트)과 상관없이 계산에 필요한 값만 담는다
public record RecommendationCandidate(
        Integer contentId,
        // 장르별 비중, 합이 1 (장르가 없으면 비어 있음)
        Map<String, Double> genres,
        // 평점 신뢰도 0~1 (평점이 없는 곡·아티스트는 인기 점수)
        double quality,
        // 최신성 0~1
        double recency,
        // 찜이 없을 때·탐색 자리에서 쓰는 인기 순서 값 (클수록 앞, 음수면 두 곳에서 제외)
        double popularity,
        // 연속 배치를 막을 묶음 (곡의 가수). 없으면 null
        Integer groupKey
) {

    // 장르 이름 목록을 같은 비중으로 나눈다 (로맨스+코미디 → 0.5, 0.5)
    public static Map<String, Double> evenGenres(List<String> genres) {
        Map<String, Double> map = new HashMap<>();
        if (genres == null || genres.isEmpty()) {
            return map;
        }
        double share = 1.0 / genres.size();
        genres.forEach(g -> map.merge(g, share, Double::sum));
        return map;
    }

    // 장르별 점수를 합이 1이 되게 맞춘다. 점수가 없으면 대표 장르 하나로 본다
    public static Map<String, Double> scoredGenres(Map<String, Double> scores, String mainGenre) {
        if (scores == null || scores.isEmpty()) {
            return mainGenre == null ? new HashMap<>() : evenGenres(List.of(mainGenre));
        }
        double sum = scores.values().stream().filter(v -> v != null && v > 0).mapToDouble(Double::doubleValue).sum();
        if (sum <= 0) {
            return mainGenre == null ? new HashMap<>() : evenGenres(List.of(mainGenre));
        }
        Map<String, Double> map = new HashMap<>();
        scores.forEach((genre, value) -> {
            if (value != null && value > 0) {
                map.put(genre, value / sum);
            }
        });
        return map;
    }

    // 올해면 1, RECENCY_YEARS 년 전이면 0. 연도를 모르면 0
    public static double recency(Integer year, int currentYear) {
        if (year == null) {
            return 0;
        }
        int age = Math.max(0, currentYear - year);
        return Math.max(0, 1 - (double) age / RecommendationWeights.RECENCY_YEARS);
    }

    public static double recency(LocalDate date, int currentYear) {
        return recency(date == null ? null : date.getYear(), currentYear);
    }

    // 청취자 수처럼 차이가 수만 배인 값을 로그로 0~1 에 맞춘다 (최댓값 = 1). 값이 없으면 0
    public static double logScale(Integer value, int max) {
        if (value == null || value <= 0 || max <= 0) {
            return 0;
        }
        return Math.min(1, Math.log10(1 + value) / Math.log10(1 + max));
    }

    // 투표가 적은 평점은 전체 평균 쪽으로 끌어내린 뒤 0~1 로 맞춘다 (10점 만점)
    public static double weightedRating(Double average, Integer votes, double meanRating, int voteFloor) {
        if (average == null || votes == null || votes <= 0) {
            return 0;
        }
        double weighted = (votes * average + voteFloor * meanRating) / (votes + voteFloor);
        return Math.max(0, Math.min(1, weighted / 10));
    }
}
