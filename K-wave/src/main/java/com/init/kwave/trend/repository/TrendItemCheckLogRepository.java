package com.init.kwave.trend.repository;

import com.init.kwave.trend.entity.TrendItemCheckLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TrendItemCheckLogRepository extends JpaRepository<TrendItemCheckLog, Integer> {

    // 최근 점검 기록 (관리 페이지)
    List<TrendItemCheckLog> findTop100ByOrderByCheckedAtDescTrendItemCheckLogIdDesc();
}
