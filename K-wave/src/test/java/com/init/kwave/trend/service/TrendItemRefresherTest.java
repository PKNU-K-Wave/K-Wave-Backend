package com.init.kwave.trend.service;

import com.init.kwave.trend.client.NaverDataLabClient;
import com.init.kwave.trend.client.NaverDataLabClient.WeekPoint;
import com.init.kwave.trend.dto.TrendItemRefreshResult;
import com.init.kwave.trend.entity.TrendBadge;
import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemCategory;
import com.init.kwave.trend.entity.TrendItemStatus;
import com.init.kwave.trend.repository.TrendItemRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrendItemRefresherTest {

    // 한국 시간 2026-11-18(수) → 지난 일요일 11-15 까지
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-18T00:00:00Z"), ZoneId.of("Asia/Seoul"));
    private static final LocalDate END = LocalDate.of(2026, 11, 15);

    private final NaverDataLabClient dataLab = mock(NaverDataLabClient.class);
    private final TrendItemRepository repository = mock(TrendItemRepository.class);
    private final TrendItemTrendWriter writer = mock(TrendItemTrendWriter.class);
    private final TrendItemRefresher refresher = new TrendItemRefresher(dataLab, repository, writer, CLOCK);

    @Test
    void 받는_기간은_시작일부터지만_최소_12주_최대_52주() {
        assertThat(TrendItemRefresher.start(LocalDate.of(2026, 11, 1), END)).isEqualTo(LocalDate.of(2026, 8, 24));
        assertThat(TrendItemRefresher.start(LocalDate.of(2026, 2, 1), END)).isEqualTo(LocalDate.of(2026, 2, 1));
        assertThat(TrendItemRefresher.start(LocalDate.of(2024, 1, 1), END)).isEqualTo(LocalDate.of(2025, 11, 17));
    }

    @Test
    void 검색이_없어_빠진_주는_0_으로_채운다() {
        List<WeekPoint> weeks = TrendItemRefresher.fillMissingWeeks(
                List.of(new WeekPoint(LocalDate.of(2026, 10, 26), 50.0), new WeekPoint(LocalDate.of(2026, 11, 9), 100.0)),
                LocalDate.of(2026, 10, 28), END);

        assertThat(weeks).containsExactly(
                new WeekPoint(LocalDate.of(2026, 10, 26), 50.0),
                new WeekPoint(LocalDate.of(2026, 11, 2), 0.0),
                new WeekPoint(LocalDate.of(2026, 11, 9), 100.0));
    }

    @Test
    void 키가_없으면_아무것도_부르지_않는다() {
        when(dataLab.isEnabled()).thenReturn(false);

        TrendItemRefreshResult result = refresher.refreshAll();

        assertThat(result.enabled()).isFalse();
        assertThat(result.periodEnd()).isEqualTo(END);
        verify(repository, never()).findAll();
    }

    @Test
    void 아이템마다_키워드로_따로_받고_하나가_실패해도_나머지는_저장한다() {
        TrendItem daebangeo = item("T0005", "대방어", "대방어|방어회");
        TrendItem broken = item("T0009", "실패", "실패");
        when(dataLab.isEnabled()).thenReturn(true);
        when(repository.findAll()).thenReturn(List.of(daebangeo, broken));
        when(dataLab.weeklyTrend(eq("대방어"), eq(List.of("대방어", "방어회")), any(), eq(END)))
                .thenReturn(List.of(new WeekPoint(LocalDate.of(2026, 10, 19), 10.0), new WeekPoint(LocalDate.of(2026, 10, 26), 20.0),
                        new WeekPoint(LocalDate.of(2026, 11, 2), 60.0), new WeekPoint(LocalDate.of(2026, 11, 9), 100.0)));
        when(dataLab.weeklyTrend(eq("실패"), anyList(), any(), any())).thenThrow(new IllegalStateException("429"));

        TrendItemRefreshResult result = refresher.refreshAll();

        assertThat(result.updated()).isEqualTo(1);
        assertThat(result.rising()).isEqualTo(1);
        assertThat(result.failed()).containsExactly("T0009: 429");
        verify(writer).save(any(), anyList(),
                eq(new TrendBadgeCalculator.Result(TrendBadge.RISING, TrendItemStatus.ACTIVE)), eq(END));
        verify(dataLab, never()).weeklyTrend(anyString(), anyList(), any(), eq(LocalDate.of(2026, 11, 22)));
    }

    private static TrendItem item(String id, String name, String keywords) {
        return TrendItem.builder().externalItemId(id).name(name).category(TrendItemCategory.FOOD)
                .searchKeywords(keywords).startedOn(LocalDate.of(2026, 11, 1)).build();
    }
}
