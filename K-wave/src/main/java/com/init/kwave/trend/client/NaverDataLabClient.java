package com.init.kwave.trend.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 네이버 데이터랩 검색어 트렌드 (NAVER API HUB). 2026-07-31 이후 발급 키는 개발자센터(openapi.naver.com)가 아니라
// API HUB 주소·헤더를 쓴다. 키가 없으면 isEnabled() 가 false 라 호출하는 쪽이 건너뛴다
@Component
public class NaverDataLabClient {

    private static final String BASE_URL = "https://naverapihub.apigw.ntruss.com";
    private static final String SEARCH_TREND = "/search-trend/v1/search";

    // week 는 주 시작일(월요일), ratio 는 요청 기간 안 최고점이 100 인 상대값
    public record WeekPoint(LocalDate week, double ratio) {
    }

    private final ObjectMapper mapper;
    private final RestClient client;
    private final String clientId;
    private final String clientSecret;

    @Autowired
    public NaverDataLabClient(ObjectMapper mapper,
                              @Value("${NAVER_DATALAB_CLIENT_ID:}") String clientId,
                              @Value("${NAVER_DATALAB_CLIENT_SECRET:}") String clientSecret) {
        this(mapper, clientId, clientSecret, buildClient());
    }

    NaverDataLabClient(ObjectMapper mapper, String clientId, String clientSecret, RestClient client) {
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

    // 같은 요청 안에서 비교한 두 검색어 묶음의 주간 추이 (둘 중 최고점이 100)
    public record Comparison(List<WeekPoint> target, List<WeekPoint> anchor) {
    }

    /** 검색어 묶음 하나의 주간 추이. 아이템끼리 기준이 섞이지 않게 아이템마다 따로 부른다 **/
    public List<WeekPoint> weeklyTrend(String groupName, List<String> keywords, LocalDate start, LocalDate end) {
        return parse(request(List.of(Map.of("groupName", groupName, "keywords", keywords)), start, end));
    }

    /** 대상 검색어와 기준 검색어를 한 요청에 넣어 크기를 비교할 수 있게 받는다 (데이터랩 값은 요청 안에서만 비교 가능) **/
    public Comparison compare(String targetName, List<String> targetKeywords, String anchorName, List<String> anchorKeywords,
                              LocalDate start, LocalDate end) {
        JsonNode root = request(List.of(
                Map.of("groupName", targetName, "keywords", targetKeywords),
                Map.of("groupName", anchorName, "keywords", anchorKeywords)), start, end);
        return parseComparison(root);
    }

    private JsonNode request(List<Map<String, Object>> groups, LocalDate start, LocalDate end) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("startDate", start.toString());
        body.put("endDate", end.toString());
        body.put("timeUnit", "week");
        body.put("keywordGroups", groups);
        String response = client.post().uri(SEARCH_TREND)
                .header("X-NCP-APIGW-API-KEY-ID", clientId)
                .header("X-NCP-APIGW-API-KEY", clientSecret)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve().body(String.class);
        try {
            return mapper.readTree(response);
        } catch (Exception e) {
            throw new IllegalStateException("데이터랩 응답을 읽지 못했습니다", e);
        }
    }

    /** results[0].data 를 주 순서대로 읽는다. 검색이 없는 주는 응답에서 빠질 수 있다 **/
    public static List<WeekPoint> parse(JsonNode root) {
        return points(root.path("results").path(0));
    }

    /** results[0] 은 대상, results[1] 은 기준 **/
    public static Comparison parseComparison(JsonNode root) {
        JsonNode results = root.path("results");
        return new Comparison(points(results.path(0)), points(results.path(1)));
    }

    private static List<WeekPoint> points(JsonNode result) {
        List<WeekPoint> points = new ArrayList<>();
        for (JsonNode point : result.path("data")) {
            points.add(new WeekPoint(LocalDate.parse(point.path("period").asText()), point.path("ratio").asDouble()));
        }
        return points;
    }
}
