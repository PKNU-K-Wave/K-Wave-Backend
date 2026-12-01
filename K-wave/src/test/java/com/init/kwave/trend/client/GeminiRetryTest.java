package com.init.kwave.trend.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

// Gemini 호출 다시 시도·예비 모델 (#137): 일시 오류는 30초 쉬고 한 번 더, 그래도 안 되면 예비 모델, 하루 한도 초과 모델은 건너뜀
class GeminiRetryTest {

    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final String PRIMARY = BASE + "gemini-3.6-flash:generateContent";
    private static final String FALLBACK = BASE + "gemini-3-flash-preview:generateContent";
    private static final String OK = """
            {"candidates":[{"content":{"parts":[{"text":"[]"}]}}]}""";
    private static final String DAILY = """
            {"error":{"code":429,"details":[{"violations":[{"quotaId":"GenerateRequestsPerDayPerProjectPerModel-FreeTier"}]},
            {"retryDelay":"3600s"}]}}""";
    private static final List<TrendSignal> SIGNALS = List.of(new TrendSignal(TrendSignal.NAVER_NEWS, "q", "두쫀쿠 열풍", "요약", "https://news/1"));

    private MockRestServiceServer server;
    private GeminiTrendClient gemini;
    private final List<Duration> sleeps = new ArrayList<>();

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://generativelanguage.googleapis.com/v1beta");
        server = MockRestServiceServer.bindTo(builder).build();
        gemini = new GeminiTrendClient(new ObjectMapper(), "key", "gemini-3.6-flash", "gemini-3-flash-preview",
                builder.build(), sleeps::add);
    }

    @Test
    void 과부하_503_은_30초_쉬고_같은_모델로_한_번_더_보낸다() {
        server.expect(requestTo(PRIMARY)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("high demand"));
        server.expect(requestTo(PRIMARY)).andRespond(withSuccess(OK, MediaType.APPLICATION_JSON));

        assertThat(classify()).isEmpty();

        server.verify();
        assertThat(sleeps).containsExactly(Duration.ofSeconds(30));
    }

    @Test
    void 기본_모델이_두_번_다_시간_초과면_예비_모델로_넘어간다() {
        server.expect(requestTo(PRIMARY)).andRespond(request -> { throw new SocketTimeoutException("Read timed out"); });
        server.expect(requestTo(PRIMARY)).andRespond(request -> { throw new SocketTimeoutException("Read timed out"); });
        server.expect(requestTo(FALLBACK)).andRespond(withSuccess(OK, MediaType.APPLICATION_JSON));

        assertThat(classify()).isEmpty();

        server.verify();
        assertThat(sleeps).hasSize(1);
    }

    @Test
    void 하루_한도를_넘은_모델은_다시_시도하지_않고_예비_모델로_가며_다음_호출부터는_건너뛴다() {
        server.expect(requestTo(PRIMARY)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body(DAILY));
        server.expect(requestTo(FALLBACK)).andRespond(withSuccess(OK, MediaType.APPLICATION_JSON));
        server.expect(requestTo(FALLBACK)).andRespond(withSuccess(OK, MediaType.APPLICATION_JSON));

        assertThat(classify()).isEmpty();
        assertThat(classify()).isEmpty();

        server.verify();
        assertThat(sleeps).isEmpty();
        assertThat(gemini.quotaExhausted()).isFalse();
    }

    @Test
    void 두_모델_모두_하루_한도면_한도_초과_예외를_던지고_더_부르지_않는다() {
        server.expect(requestTo(PRIMARY)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body(DAILY));
        server.expect(requestTo(FALLBACK)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body(DAILY));

        assertThatThrownBy(this::classify).isInstanceOf(GeminiQuotaExceededException.class);
        assertThat(gemini.quotaExhausted()).isTrue();
        // 막힌 동안에는 요청을 보내지 않는다
        assertThatThrownBy(this::classify).isInstanceOf(GeminiQuotaExceededException.class);

        server.verify();
    }

    @Test
    void 요청_자체_오류_400_은_같은_모델로_다시_보내지_않고_예비_모델로_간다() {
        server.expect(requestTo(PRIMARY)).andRespond(withStatus(HttpStatus.BAD_REQUEST).body("bad schema"));
        server.expect(requestTo(FALLBACK)).andRespond(withSuccess(OK, MediaType.APPLICATION_JSON));

        assertThat(classify()).isEmpty();

        server.verify();
        assertThat(sleeps).isEmpty();
    }

    @Test
    void 모두_실패하면_모델별_이유를_담아_실패한다() {
        server.expect(requestTo(PRIMARY)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("high demand"));
        server.expect(requestTo(PRIMARY)).andRespond(request -> { throw new SocketTimeoutException("Read timed out"); });
        server.expect(requestTo(FALLBACK)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("high demand"));

        assertThatThrownBy(this::classify).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("gemini-3.6-flash 1회째").hasMessageContaining("503")
                .hasMessageContaining("gemini-3.6-flash 2회째").hasMessageContaining("timed out")
                .hasMessageContaining("gemini-3-flash-preview 1회째");
        server.verify();
    }

    @Test
    void 예비_모델이_없거나_기본과_같으면_기본_모델만_쓴다() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://generativelanguage.googleapis.com/v1beta");
        MockRestServiceServer only = MockRestServiceServer.bindTo(builder).build();
        GeminiTrendClient single = new GeminiTrendClient(new ObjectMapper(), "key", "gemini-3.6-flash", "gemini-3.6-flash",
                builder.build(), sleeps::add);
        only.expect(requestTo(PRIMARY)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        only.expect(requestTo(PRIMARY)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> single.classify(SIGNALS, List.of(), List.of(), List.of())).isInstanceOf(IllegalStateException.class);
        only.verify();
    }

    @Test
    void 메시지_없는_예외도_종류가_보이게_설명한다() {
        assertThat(GeminiTrendClient.describe(new CancellationException())).isEqualTo("CancellationException");
        assertThat(GeminiTrendClient.describe(new IllegalStateException(null, new CancellationException())))
                .isEqualTo("IllegalStateException ← CancellationException");
        assertThat(GeminiTrendClient.describe(new IllegalStateException("한도\n초과"))).isEqualTo("IllegalStateException: 한도 초과");
    }

    private List<GeminiTrendClient.CandidateDraft> classify() {
        return gemini.classify(SIGNALS, List.of(), List.of(), List.of());
    }
}
