package com.init.kwave.trend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;

// 유행 아이템의 주간 검색 비율 (그 아이템 기간 안의 최고점이 100)
@Entity
@Table(name = "trend_item_search_point")
@IdClass(TrendItemSearchPoint.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TrendItemSearchPoint {

    @Id
    @Column(name = "trend_item_id")
    private Integer trendItemId;

    @Id
    @Column(name = "week_start")
    private LocalDate weekStart;

    @Column(name = "ratio", nullable = false, precision = 7, scale = 3)
    private BigDecimal ratio;

    public TrendItemSearchPoint(Integer trendItemId, LocalDate weekStart, BigDecimal ratio) {
        this.trendItemId = trendItemId;
        this.weekStart = weekStart;
        this.ratio = ratio;
    }

    @NoArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private Integer trendItemId;
        private LocalDate weekStart;

        public Key(Integer trendItemId, LocalDate weekStart) {
            this.trendItemId = trendItemId;
            this.weekStart = weekStart;
        }
    }
}
