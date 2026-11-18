package com.init.kwave.trend.service;

import com.init.kwave.trend.entity.TrendBadge;
import com.init.kwave.trend.entity.TrendItemStatus;

import java.util.List;

// 주간 검색 비율로 배지와 상태를 정한다. 기준값은 실제 데이터를 보며 조정한다
public final class TrendBadgeCalculator {

    // 최근 2주 평균이 그 전 2주 평균의 1.3배 이상이면 급상승
    static final double RISING_RATE = 1.3;
    // 다만 정점의 20% 도 안 되는 낮은 값끼리의 변화는 급상승으로 보지 않는다 (잡음)
    static final double RISING_FLOOR = 0.2;
    // 최근 값이 정점의 절반 이하면 끝물
    static final double FADING_RATE = 0.5;
    // 끝물이 이 주 수만큼 이어지면 유행 지난 아이템
    static final int PAST_AFTER_WEEKS = 4;

    public record Result(TrendBadge badge, TrendItemStatus status) {
    }

    private TrendBadgeCalculator() {
    }

    /** ratios 는 오래된 주부터. 2주씩 비교하려면 4주가 필요해서 그보다 짧으면 유행 중으로 둔다 **/
    public static Result calculate(List<Double> ratios) {
        if (ratios.size() < 4) {
            return new Result(TrendBadge.STEADY, TrendItemStatus.ACTIVE);
        }
        double peak = ratios.stream().mapToDouble(Double::doubleValue).max().orElse(0);
        if (peak <= 0) {
            return new Result(TrendBadge.STEADY, TrendItemStatus.ACTIVE);
        }
        int n = ratios.size();
        double recent = (ratios.get(n - 1) + ratios.get(n - 2)) / 2;
        double previous = (ratios.get(n - 3) + ratios.get(n - 4)) / 2;
        boolean rising = recent >= peak * RISING_FLOOR
                && (previous <= 0 || recent >= previous * RISING_RATE);
        if (rising) {
            return new Result(TrendBadge.RISING, TrendItemStatus.ACTIVE);
        }
        double fadingLine = peak * FADING_RATE;
        if (ratios.get(n - 1) > fadingLine) {
            return new Result(TrendBadge.STEADY, TrendItemStatus.ACTIVE);
        }
        int fadingWeeks = 0;
        for (int i = n - 1; i >= 0 && ratios.get(i) <= fadingLine; i--) {
            fadingWeeks++;
        }
        return new Result(TrendBadge.FADING,
                fadingWeeks >= PAST_AFTER_WEEKS ? TrendItemStatus.PAST : TrendItemStatus.ACTIVE);
    }
}
