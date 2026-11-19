package com.init.kwave.trend.service;

import com.init.kwave.trend.client.NaverDataLabClient;
import com.init.kwave.trend.client.NaverDataLabClient.Comparison;
import com.init.kwave.trend.client.NaverDataLabClient.WeekPoint;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrendSearchScorerTest {

    // 한국 시간 2026-11-19(목) → 지난 일요일 11-15 까지 8주
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-19T00:00:00Z"), ZoneId.of("Asia/Seoul"));

    private final NaverDataLabClient dataLab = mock(NaverDataLabClient.class);
    private final TrendSearchScorer scorer = new TrendSearchScorer(dataLab, CLOCK);

    @Test
    void 점수는_후보_최고값을_기준_키워드_평균으로_나눈_백분율() {
        Comparison comparison = new Comparison(points(10, 40, 30), points(20, 20, 20));

        assertThat(TrendSearchScorer.calculate(comparison)).contains(200.0);
        // 기준 키워드가 비면 계산할 수 없음
        assertThat(TrendSearchScorer.calculate(new Comparison(points(10), List.of()))).isEmpty();
        // 후보 검색이 전혀 없으면 0
        assertThat(TrendSearchScorer.calculate(new Comparison(List.of(), points(20)))).contains(0.0);
    }

    @Test
    void 기준은_50_이상() {
        assertThat(TrendSearchScorer.passes(50)).isTrue();
        assertThat(TrendSearchScorer.passes(49.9)).isFalse();
    }

    @Test
    void 지난_일요일까지_8주를_떡볶이와_한_요청으로_비교한다() {
        when(dataLab.isEnabled()).thenReturn(true);
        when(dataLab.compare(eq("베스티"), eq(List.of("베스티")), eq("떡볶이"), eq(List.of("떡볶이")),
                eq(LocalDate.of(2026, 9, 21)), eq(LocalDate.of(2026, 11, 15))))
                .thenReturn(new Comparison(points(87.4, 80), points(10, 10)));

        assertThat(scorer.score("베스티", List.of("베스티"))).contains(874.0);
    }

    @Test
    void 키가_없거나_호출이_실패하면_점수를_못_구한다() {
        when(dataLab.isEnabled()).thenReturn(false);
        assertThat(scorer.score("베스티", List.of("베스티"))).isEmpty();
        verify(dataLab, never()).compare(anyString(), anyList(), anyString(), anyList(), any(), any());

        when(dataLab.isEnabled()).thenReturn(true);
        when(dataLab.compare(anyString(), anyList(), anyString(), anyList(), any(), any()))
                .thenThrow(new IllegalStateException("429"));
        assertThat(scorer.score("베스티", List.of("베스티"))).isEqualTo(Optional.empty());
    }

    private static List<WeekPoint> points(double... ratios) {
        LocalDate week = LocalDate.of(2026, 9, 21);
        List<WeekPoint> points = new java.util.ArrayList<>();
        for (double ratio : ratios) {
            points.add(new WeekPoint(week, ratio));
            week = week.plusWeeks(1);
        }
        return points;
    }
}
