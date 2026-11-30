package com.init.kwave.trend.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

// 네이버 뉴스 검색 (NAVER API HUB, 데이터랩과 같은 키). 키가 없으면 isEnabled() 가 false
@Component
public class NaverNewsClient {

    private static final String BASE_URL = "https://naverapihub.apigw.ntruss.com";
    private static final String NEWS = "/search/v1/news?query={query}&display={display}&sort=date";
    private static final String NEWS_RELEVANT = "/search/v1/news?query={query}&display={display}&sort=sim";
    private static final String TAG = "<[^>]+>";

    private final ObjectMapper mapper;
    private final RestClient client;
    private final String clientId;
    private final String clientSecret;

    @Autowired
    public NaverNewsClient(ObjectMapper mapper,
                           @Value("${NAVER_DATALAB_CLIENT_ID:}") String clientId,
                           @Value("${NAVER_DATALAB_CLIENT_SECRET:}") String clientSecret) {
        this(mapper, clientId, clientSecret, buildClient());
    }

    NaverNewsClient(ObjectMapper mapper, String clientId, String clientSecret, RestClient client) {
        this.mapper = mapper;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.client = client;
    }

    private static RestClient buildClient() {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(15));
        return RestClient.builder().baseUrl(BASE_URL).requestFactory(factory).build();
    }

    public boolean isEnabled() {
        return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
    }

    /** 검색어로 최신 기사 display 건 **/
    public List<TrendSignal> latest(String query, int display) {
        return search(NEWS, query, display);
    }

    /** 검색어와 가장 관련 있는 기사 display 건 (정확도순, 대표 기사 후보 찾기용) **/
    public List<TrendSignal> relevant(String query, int display) {
        return search(NEWS_RELEVANT, query, display);
    }

    private List<TrendSignal> search(String uri, String query, int display) {
        String body = client.get().uri(uri, query, display)
                .header("X-NCP-APIGW-API-KEY-ID", clientId)
                .header("X-NCP-APIGW-API-KEY", clientSecret)
                .retrieve().body(String.class);
        try {
            return parse(query, mapper.readTree(body));
        } catch (Exception e) {
            throw new IllegalStateException("네이버 뉴스 응답을 읽지 못했습니다", e);
        }
    }

    /** 제목·요약의 <b> 태그와 HTML 엔티티를 지운다. 원문 링크가 있으면 원문 링크 **/
    public static List<TrendSignal> parse(String query, JsonNode root) {
        List<TrendSignal> signals = new ArrayList<>();
        for (JsonNode item : root.path("items")) {
            String link = item.path("originallink").asText();
            signals.add(new TrendSignal(TrendSignal.NAVER_NEWS, query,
                    clean(item.path("title").asText()), clean(item.path("description").asText()),
                    link.isBlank() ? item.path("link").asText() : link));
        }
        return signals;
    }

    private static String clean(String value) {
        return HtmlUtils.htmlUnescape(value.replaceAll(TAG, "")).trim();
    }
}
