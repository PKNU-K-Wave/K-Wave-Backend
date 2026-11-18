package com.init.kwave.trend.dto;

import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemSearchPoint;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// 유행 아이템 상세: 카드 내용 + 검색 추이 전체, 근거 기사, 이미지 출처
public record TrendItemDetailResponse(
        TrendItemResponse item,
        LocalDate startedOn,
        String referenceUrl,
        String imageAuthor,
        String imageLicense,
        String imageSourceUrl,
        List<SearchPoint> searchTrend
) {
    // week 는 주 시작(월요일), ratio 는 이 아이템 기간 안 최고점이 100 인 상대값 (검색 횟수 아님)
    public record SearchPoint(LocalDate week, BigDecimal ratio) {
        public static SearchPoint from(TrendItemSearchPoint point) {
            return new SearchPoint(point.getWeekStart(), point.getRatio());
        }
    }

    public static TrendItemDetailResponse of(TrendItem item, TrendItemResponse card, List<TrendItemSearchPoint> points) {
        return new TrendItemDetailResponse(card, item.getStartedOn(), item.getReferenceUrl(), item.getImageAuthor(),
                item.getImageLicense(), item.getImageSourceUrl(), points.stream().map(SearchPoint::from).toList());
    }
}
