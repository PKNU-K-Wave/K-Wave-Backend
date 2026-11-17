package com.init.kwave.trend.service;

import com.init.kwave.trend.entity.TrendChartEntry;
import com.init.kwave.trend.entity.TrendSource;
import com.init.kwave.trend.repository.TrendChartEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

// 한 기간의 차트를 통째로 바꿔 저장한다. 외부 호출은 트랜잭션 밖(TrendChartCollector)에서 끝낸 뒤 부른다
@Service
@RequiredArgsConstructor
public class TrendChartWriter {

    private final TrendChartEntryRepository repository;

    @Transactional
    public void replace(TrendSource source, LocalDate periodDate, List<TrendChartEntry> entries) {
        repository.deleteBySourceAndPeriodDate(source, periodDate);
        repository.saveAll(entries);
    }
}
