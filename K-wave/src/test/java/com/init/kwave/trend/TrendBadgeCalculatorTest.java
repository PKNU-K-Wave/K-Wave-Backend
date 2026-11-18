package com.init.kwave.trend;

import com.init.kwave.trend.entity.TrendBadge;
import com.init.kwave.trend.entity.TrendItemStatus;
import com.init.kwave.trend.service.TrendBadgeCalculator;
import com.init.kwave.trend.service.TrendBadgeCalculator.Result;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TrendBadgeCalculatorTest {

    @Test
    void 최근_2주가_직전_2주의_1_3배_이상이면_급상승() {
        // 2026-11-18 실제 대방어 추이 (9월 중순 → 11/9 주)
        Result result = TrendBadgeCalculator.calculate(List.of(3.7, 4.1, 6.7, 10.9, 18.6, 31.7, 50.0, 72.8, 100.0));

        assertThat(result).isEqualTo(new Result(TrendBadge.RISING, TrendItemStatus.ACTIVE));
    }

    @Test
    void 정점의_20퍼센트도_안_되는_낮은_값끼리의_변화는_급상승이_아니다() {
        Result result = TrendBadgeCalculator.calculate(List.of(100.0, 40.0, 2.0, 2.0, 5.0, 6.0));

        assertThat(result.badge()).isEqualTo(TrendBadge.FADING);
    }

    @Test
    void 최근_값이_정점의_절반을_넘으면_유행_중() {
        assertThat(TrendBadgeCalculator.calculate(List.of(60.0, 100.0, 80.0, 75.0, 70.0)))
                .isEqualTo(new Result(TrendBadge.STEADY, TrendItemStatus.ACTIVE));
    }

    @Test
    void 끝물이_3주면_유행_중_목록에_남고_4주면_유행_지난_아이템() {
        assertThat(TrendBadgeCalculator.calculate(List.of(100.0, 90.0, 40.0, 30.0, 20.0)))
                .isEqualTo(new Result(TrendBadge.FADING, TrendItemStatus.ACTIVE));
        assertThat(TrendBadgeCalculator.calculate(List.of(100.0, 90.0, 40.0, 30.0, 20.0, 15.0)))
                .isEqualTo(new Result(TrendBadge.FADING, TrendItemStatus.PAST));
    }

    @Test
    void 유행이_지났다가_다시_뜨면_ACTIVE_로_돌아온다() {
        // 지난겨울 정점 → 여름 내내 낮음 → 이번 겨울 다시 상승 (대방어 같은 계절 아이템)
        Result result = TrendBadgeCalculator.calculate(List.of(100.0, 20.0, 10.0, 10.0, 10.0, 10.0, 30.0, 60.0));

        assertThat(result).isEqualTo(new Result(TrendBadge.RISING, TrendItemStatus.ACTIVE));
    }

    @Test
    void 네_주보다_짧거나_검색이_전혀_없으면_유행_중으로_둔다() {
        assertThat(TrendBadgeCalculator.calculate(List.of(100.0, 10.0, 5.0)).badge()).isEqualTo(TrendBadge.STEADY);
        assertThat(TrendBadgeCalculator.calculate(List.of(0.0, 0.0, 0.0, 0.0, 0.0)).badge()).isEqualTo(TrendBadge.STEADY);
    }
}
