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
    private final TrendItemRefresher itemRefresher;
    private final TrendCandidateCollector candidateCollector;
    private final TrendCandidateRescorer candidateRescorer;

    // 매일 오전 8시. 점수 없는 대기 후보를 먼저 정리하고(검색량 기준 이전에 쌓인 후보, 데이터랩 장애로 점수를 못 구한 후보),
    // 뉴스·인기 검색어에서 새 후보를 모은다 (관리 페이지에서 승인 대기). 정리가 실패해도 수집은 한다
    @Scheduled(cron = "0 0 8 * * *", zone = TrendConfig.KOREA_ZONE)
    public void collectCandidates() {
        try {
            log.info("대기 후보 검색량 정리: {}", candidateRescorer.rescorePending());
        } catch (Exception e) {
            log.warn("대기 후보 검색량 정리 실패: {}", e.getMessage());
        }
        try {
            log.info("유행 아이템 후보 수집: {}", candidateCollector.collect());
        } catch (Exception e) {
            log.warn("유행 아이템 후보 수집 실패: {}", e.getMessage());
        }
    }

    // 매주 월요일 오전 7시. 지난주(월~일)가 끝난 뒤 유행 아이템 검색 추이·배지를 다시 계산한다
    @Scheduled(cron = "0 0 7 * * MON", zone = TrendConfig.KOREA_ZONE)
    public void refreshTrendItems() {
        try {
            log.info("유행 아이템 검색 추이 갱신: {}", itemRefresher.refreshAll());
        } catch (Exception e) {
            log.warn("유행 아이템 검색 추이 갱신 실패, 직전 값 유지: {}", e.getMessage());
        }
    }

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
