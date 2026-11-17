package com.init.kwave.trend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;

// 트렌드 수집 스케줄 활성화와 기준 시계 (차트 날짜는 한국 시간 기준)
@Configuration
@EnableScheduling
public class TrendConfig {

    public static final String KOREA_ZONE = "Asia/Seoul";

    @Bean
    public Clock trendClock() {
        return Clock.system(ZoneId.of(KOREA_ZONE));
    }
}
