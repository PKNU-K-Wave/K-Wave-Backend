package com.init.kwave.trend.repository;

import com.init.kwave.trend.entity.TrendChartEntry;
import com.init.kwave.trend.entity.TrendSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TrendChartEntryRepository extends JpaRepository<TrendChartEntry, Integer> {

    // 출처의 가장 최근 기간
    @Query("select max(e.periodDate) from TrendChartEntry e where e.source = :source")
    Optional<LocalDate> findLatestPeriod(@Param("source") TrendSource source);

    List<TrendChartEntry> findBySourceAndPeriodDateOrderByRankNoAsc(TrendSource source, LocalDate periodDate);

    boolean existsBySourceAndPeriodDate(TrendSource source, LocalDate periodDate);

    // 같은 기간을 다시 받으면 통째로 바꾼다 (flush 해서 유니크 키 충돌 없이 바로 다시 넣을 수 있게)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from TrendChartEntry e where e.source = :source and e.periodDate = :periodDate")
    int deleteBySourceAndPeriodDate(@Param("source") TrendSource source, @Param("periodDate") LocalDate periodDate);
}
