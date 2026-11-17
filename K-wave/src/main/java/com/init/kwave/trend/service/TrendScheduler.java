package com.init.kwave.trend.service;

import com.init.kwave.trend.config.TrendConfig;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 정해진 시각에 외부 차트를 받는다. 실패하면 로그만 남기고 직전 저장본을 그대로 둔다.
// KWAVE_TREND_COLLECT_ENABLED=false 로 끌 수 있다 (로컬 개발 등)
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "KWAVE_TREND_COLLECT_ENABLED", havingValue = "true", matchIfMissing = true)
public class TrendScheduler {

    private static final Logger log = LoggerFactory.getLogger(TrendScheduler.class);

    private final TrendChartCollector collector;

    // 매일 오전 6시 (Apple 차트는 하루 단위로 바뀐다)
    @Scheduled(cron = "0 0 6 * * *", zone = TrendConfig.KOREA_ZONE)
    public void collectAppleMusic() {
        try {
            log.info("Apple Music 차트 수집: {}", collector.collectAppleMusic());
        } catch (Exception e) {
            log.warn("Apple Music 차트 수집 실패, 직전 저장본 유지: {}", e.getMessage());
        }
    }

    // 수·목 오전 9시. Netflix 는 미국 화요일에 공개해서 한국 수요일에 받고, 늦게 올라오는 주는 목요일에 다시 확인한다
    @Scheduled(cron = "0 0 9 * * WED,THU", zone = TrendConfig.KOREA_ZONE)
    public void collectNetflix() {
        try {
            log.info("Netflix Top 10 수집: {}", collector.collectNetflix(false));
        } catch (Exception e) {
            log.warn("Netflix Top 10 수집 실패, 직전 저장본 유지: {}", e.getMessage());
        }
    }
}
