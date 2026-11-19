package com.init.kwave.trend.service;

import com.init.kwave.trend.client.NaverDataLabClient;
import com.init.kwave.trend.client.NaverDataLabClient.Comparison;
import com.init.kwave.trend.client.NaverDataLabClient.WeekPoint;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;

// 유행 후보의 검색량 점수: 최근 8주 후보 최고 검색 비율 ÷ 기준 키워드 평균 × 100.
// 데이터랩은 요청 안 상대값만 주므로 늘 꾸준히 검색되는 기준 키워드와 한 요청에 넣어 비교한다.
// 기준값은 2026-11-19 로컬 후보 17개 + 유행 아이템 7개로 정함 (아이템은 모두 59 이상, 거의 안 찾는 후보는 10 미만)
@Slf4j
@Service
public class TrendSearchScorer {

    static final String ANCHOR = "떡볶이";
    static final double MIN_SCORE = 50;
    static final int WEEKS = 8;

    private final NaverDataLabClient dataLab;
    private final Clock clock;

    public TrendSearchScorer(NaverDataLabClient dataLab, Clock trendClock) {
        this.dataLab = dataLab;
        this.clock = trendClock;
    }

    /** 점수. 키가 없거나 호출이 실패하거나 기준 키워드 값이 비면 empty (못 구한 것이지 낮은 것이 아님) **/
    public Optional<Double> score(String name, List<String> keywords) {
        if (!dataLab.isEnabled() || keywords == null || keywords.isEmpty()) {
            return Optional.empty();
        }
        // 이번 주는 아직 안 끝났으니 지난 일요일까지
        LocalDate end = LocalDate.now(clock).with(TemporalAdjusters.previous(DayOfWeek.SUNDAY));
        LocalDate start = end.minusWeeks(WEEKS).plusDays(1);
        try {
            return calculate(dataLab.compare(name, keywords.stream().limit(20).toList(), ANCHOR, List.of(ANCHOR), start, end));
        } catch (Exception e) {
            log.warn("후보 '{}' 검색량 점수 계산 실패: {}", name, e.getMessage());
            return Optional.empty();
        }
    }

    public static boolean passes(double score) {
        return score >= MIN_SCORE;
    }

    static Optional<Double> calculate(Comparison comparison) {
        double anchorAverage = comparison.anchor().stream().mapToDouble(WeekPoint::ratio).average().orElse(0);
        if (anchorAverage <= 0) {
            return Optional.empty();
        }
        double targetPeak = comparison.target().stream().mapToDouble(WeekPoint::ratio).max().orElse(0);
        return Optional.of(targetPeak / anchorAverage * 100);
    }
}
