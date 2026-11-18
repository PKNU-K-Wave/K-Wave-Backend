package com.init.kwave.trend.repository;

import com.init.kwave.trend.entity.TrendItemSearchPoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface TrendItemSearchPointRepository extends JpaRepository<TrendItemSearchPoint, TrendItemSearchPoint.Key> {

    List<TrendItemSearchPoint> findByTrendItemIdOrderByWeekStartAsc(Integer trendItemId);

    List<TrendItemSearchPoint> findByTrendItemIdInOrderByWeekStartAsc(Collection<Integer> trendItemIds);

    // 다시 받으면 아이템의 추이를 통째로 바꾼다 (요청마다 최고점 기준이 달라져서 일부만 바꿀 수 없다)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from TrendItemSearchPoint p where p.trendItemId = :trendItemId")
    int deleteByTrendItemId(@Param("trendItemId") Integer trendItemId);
}
