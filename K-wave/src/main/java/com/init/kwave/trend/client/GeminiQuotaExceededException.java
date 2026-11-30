package com.init.kwave.trend.client;

import java.time.Instant;

// Gemini 하루 요청 한도를 다 씀 (무료 등급은 모델당 하루 20번). 풀릴 때까지 다시 부르지 않는다 (#131)
public class GeminiQuotaExceededException extends IllegalStateException {

    private final Instant until;

    public GeminiQuotaExceededException(Instant until) {
        super("Gemini 하루 요청 한도 초과 (풀리는 시각 " + until + ")");
        this.until = until;
    }

    public Instant until() {
        return until;
    }
}
