package com.init.kwave.trend.service;

import com.init.kwave.trend.dto.TrendChartItemResponse;
import com.init.kwave.trend.dto.TrendChartSectionResponse;
import com.init.kwave.trend.dto.TrendsResponse;
import com.init.kwave.trend.entity.TrendChartEntry;
import com.init.kwave.trend.entity.TrendItemStatus;
import com.init.kwave.trend.entity.TrendSource;
import com.init.kwave.trend.repository.TrendChartEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

// 저장해 둔 차트 중 출처별 가장 최근 기간을 보여 준다 (외부를 직접 부르지 않는다)
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TrendService {

    // Netflix 주간은 월요일~일요일, period_date 는 일요일
    private static final int NETFLIX_WEEK_DAYS = 6;

    private final TrendChartEntryRepository repository;
    private final TrendItemService itemService;
    private final TrendSongNameLoader songNameLoader;

    public TrendsResponse getTrends(String language) {
        return new TrendsResponse(
                latest(TrendSource.APPLE_MUSIC, 0, language),
                latest(TrendSource.NETFLIX_TV, NETFLIX_WEEK_DAYS, language),
                itemService.getItems(TrendItemStatus.ACTIVE, language),
                itemService.getItems(TrendItemStatus.PAST, language));
    }

    private TrendChartSectionResponse latest(TrendSource source, int daysBeforeEnd, String language) {
        return repository.findLatestPeriod(source)
                .map(period -> section(period, daysBeforeEnd,
                        repository.findBySourceAndPeriodDateOrderByRankNoAsc(source, period), language))
                .orElseGet(TrendChartSectionResponse::empty);
    }

    private TrendChartSectionResponse section(LocalDate period, int daysBeforeEnd,
                                              List<TrendChartEntry> entries, String language) {
        TrendSongNameLoader.LinkedNames names = songNameLoader.load(entries, language);
        return new TrendChartSectionResponse(
                period.minusDays(daysBeforeEnd),
                period,
                entries.isEmpty() ? null : entries.get(0).getFetchedAt(),
                entries.stream()
                        .map(entry -> TrendChartItemResponse.from(entry, language, names.songTitle(entry), names.artistName(entry)))
                        .toList());
    }
}
