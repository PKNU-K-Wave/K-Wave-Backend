package com.init.kwave.trend.service;

import com.init.kwave.trend.client.NaverDataLabClient;
import com.init.kwave.trend.client.NaverDataLabClient.WeekPoint;
import com.init.kwave.trend.dto.TrendItemRefreshResult;
import com.init.kwave.trend.entity.TrendBadge;
import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemSearchPoint;
import com.init.kwave.trend.entity.TrendItemStatus;
import com.init.kwave.trend.repository.TrendItemRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// 유행 아이템마다 데이터랩 주간 검색 추이를 받아 배지·상태를 다시 계산한다.
// 유행 지난 아이템도 다시 받는다 (대방어 같은 계절 아이템이 다시 뜨면 ACTIVE 로 돌아온다)
@Slf4j
@Service
public class TrendItemRefresher {

    // 시작일이 최근이어도 평소 수준과 비교할 수 있게 최소 12주를 받는다
    static final int MIN_WEEKS = 12;
    // 오래된 아이템도 최대 1년까지만 받는다
    static final int MAX_WEEKS = 52;

    private final NaverDataLabClient dataLab;
    private final TrendItemRepository itemRepository;
    private final TrendItemTrendWriter writer;
    private final Clock clock;

    public TrendItemRefresher(NaverDataLabClient dataLab, TrendItemRepository itemRepository,
                              TrendItemTrendWriter writer, Clock trendClock) {
        this.dataLab = dataLab;
        this.itemRepository = itemRepository;
        this.writer = writer;
        this.clock = trendClock;
    }

    public TrendItemRefreshResult refreshAll() {
        LocalDate end = lastCompletedWeekEnd();
        if (!dataLab.isEnabled()) {
            return new TrendItemRefreshResult(false, end, 0, 0, 0, 0, List.of());
        }
        int updated = 0, rising = 0, fading = 0, past = 0;
        List<String> failed = new ArrayList<>();
        for (TrendItem item : itemRepository.findAll()) {
            // 내린 아이템은 검색 추이를 다시 구하지 않는다
            if (item.isHidden()) {
                continue;
            }
            try {
                TrendBadgeCalculator.Result result = refresh(item, end);
                updated++;
                rising += result.badge() == TrendBadge.RISING ? 1 : 0;
                fading += result.badge() == TrendBadge.FADING ? 1 : 0;
                past += result.status() == TrendItemStatus.PAST ? 1 : 0;
            } catch (Exception e) {
                log.warn("유행 아이템 '{}' 검색 추이 갱신 실패, 직전 값 유지: {}", item.getName(), e.getMessage());
                failed.add(item.getExternalItemId() + ": " + e.getMessage());
            }
        }
        return new TrendItemRefreshResult(true, end, updated, rising, fading, past, failed);
    }

    /** 아이템 하나만 바로 계산한다 (후보 승인 직후). 키가 없거나 실패하면 empty, 다음 주 정기 갱신 때 다시 계산된다 **/
    public Optional<TrendBadgeCalculator.Result> refreshOne(Integer trendItemId) {
        if (!dataLab.isEnabled()) {
            return Optional.empty();
        }
        return itemRepository.findById(trendItemId).flatMap(item -> {
            try {
                return Optional.of(refresh(item, lastCompletedWeekEnd()));
            } catch (Exception e) {
                log.warn("유행 아이템 '{}' 검색 추이 계산 실패: {}", item.getName(), e.getMessage());
                return Optional.empty();
            }
        });
    }

    private TrendBadgeCalculator.Result refresh(TrendItem item, LocalDate end) {
        LocalDate start = start(item.getStartedOn(), end);
        List<WeekPoint> weeks = fillMissingWeeks(dataLab.weeklyTrend(item.getName(), item.keywords(), start, end), start, end);
        TrendBadgeCalculator.Result result = TrendBadgeCalculator.calculate(weeks.stream().map(WeekPoint::ratio).toList());
        writer.save(item.getTrendItemId(), toEntities(item.getTrendItemId(), weeks), result, end);
        return result;
    }

    // 이번 주는 아직 안 끝났으니 지난 일요일까지만 본다
    private LocalDate lastCompletedWeekEnd() {
        return LocalDate.now(clock).with(TemporalAdjusters.previous(DayOfWeek.SUNDAY));
    }

    // 시작일부터, 단 최소 12주·최대 52주
    static LocalDate start(LocalDate startedOn, LocalDate end) {
        LocalDate earliest = end.minusWeeks(MAX_WEEKS).plusDays(1);
        LocalDate latest = end.minusWeeks(MIN_WEEKS).plusDays(1);
        LocalDate start = startedOn.isAfter(latest) ? latest : startedOn;
        return start.isBefore(earliest) ? earliest : start;
    }

    // 검색이 없던 주는 응답에서 빠지므로 0 으로 채운다 (주 시작 월요일 기준)
    static List<WeekPoint> fillMissingWeeks(List<WeekPoint> points, LocalDate start, LocalDate end) {
        Map<LocalDate, Double> byWeek = new HashMap<>();
        points.forEach(point -> byWeek.put(point.week(), point.ratio()));
        List<WeekPoint> weeks = new ArrayList<>();
        LocalDate week = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for (; !week.isAfter(end); week = week.plusWeeks(1)) {
            weeks.add(new WeekPoint(week, byWeek.getOrDefault(week, 0.0)));
        }
        return weeks;
    }

    private static List<TrendItemSearchPoint> toEntities(Integer trendItemId, List<WeekPoint> weeks) {
        return weeks.stream()
                .map(w -> new TrendItemSearchPoint(trendItemId, w.week(),
                        BigDecimal.valueOf(w.ratio()).setScale(3, RoundingMode.HALF_UP)))
                .toList();
    }
}
