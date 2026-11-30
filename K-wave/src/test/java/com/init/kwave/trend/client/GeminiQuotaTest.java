package com.init.kwave.trend.client;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

// Gemini 429 응답에서 하루 한도 초과만 골라 풀리는 시각을 읽는다 (#131, 무료 등급 모델당 하루 20번)
class GeminiQuotaTest {

    private static final Instant NOW = Instant.parse("2026-11-30T14:00:00Z");

    @Test
    void 하루_한도_초과면_retryDelay_뒤까지_막고_분당_한도면_막지_않는다() {
        String daily = """
                {"error":{"code":429,"details":[{"violations":[{"quotaId":"GenerateRequestsPerDayPerProjectPerModel-FreeTier",
                "quotaValue":"20"}]},{"@type":"type.googleapis.com/google.rpc.RetryInfo","retryDelay": "63806s"}]}}""";
        String minute = """
                {"error":{"code":429,"details":[{"violations":[{"quotaId":"GenerateRequestsPerMinutePerProjectPerModel-FreeTier"}]},
                {"retryDelay":"30s"}]}}""";

        assertThat(GeminiTrendClient.dailyQuotaResetAt(daily, NOW)).isEqualTo(NOW.plusSeconds(63806));
        assertThat(GeminiTrendClient.dailyQuotaResetAt(minute, NOW)).isNull();
        assertThat(GeminiTrendClient.dailyQuotaResetAt("{\"quotaId\":\"PerDay\"}", NOW)).isEqualTo(NOW.plus(Duration.ofHours(24)));
        assertThat(GeminiTrendClient.dailyQuotaResetAt(null, NOW)).isNull();
    }
}
