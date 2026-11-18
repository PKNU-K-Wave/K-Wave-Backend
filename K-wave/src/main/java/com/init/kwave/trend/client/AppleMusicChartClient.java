package com.init.kwave.trend.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

// Apple Music 한국 인기곡 차트 (Apple Marketing Tools RSS, 키 없음)
@Component
public class AppleMusicChartClient {

    private static final String KOREA_TOP_SONGS = "https://rss.marketingtools.apple.com/api/v2/kr/music/most-played/%d/songs.json";
    // 목록 카드용 커버 크기 (피드는 100x100 을 준다)
    private static final String ARTWORK_100 = "100x100bb";
    private static final String ARTWORK_300 = "300x300bb";

    public record ChartSong(int rank, String trackId, String title, String artistId, String artistName,
                            String artworkUrl, String url) {
    }

    private final ObjectMapper mapper;
    private final RestClient client;

    @Autowired
    public AppleMusicChartClient(ObjectMapper mapper) {
        this(mapper, buildClient());
    }

    AppleMusicChartClient(ObjectMapper mapper, RestClient client) {
        this.mapper = mapper;
        this.client = client;
    }

    private static RestClient buildClient() {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NORMAL).build());
        factory.setReadTimeout(Duration.ofSeconds(20));
        return RestClient.builder().requestFactory(factory).build();
    }

    /** 한국 인기곡 상위 limit 곡 **/
    public List<ChartSong> fetchKoreaTopSongs(int limit) {
        String body = client.get().uri(String.format(KOREA_TOP_SONGS, limit)).retrieve().body(String.class);
        try {
            return parse(mapper.readTree(body));
        } catch (Exception e) {
            throw new IllegalStateException("Apple Music 차트 응답을 읽지 못했습니다", e);
        }
    }

    /** 피드 JSON 을 순위대로 읽는다. 순위는 results 순서 **/
    public static List<ChartSong> parse(JsonNode root) {
        JsonNode results = root.path("feed").path("results");
        List<ChartSong> songs = new ArrayList<>();
        for (int i = 0; i < results.size(); i++) {
            JsonNode r = results.get(i);
            songs.add(new ChartSong(i + 1,
                    text(r, "id"), text(r, "name"), text(r, "artistId"), text(r, "artistName"),
                    largerArtwork(text(r, "artworkUrl100")), text(r, "url")));
        }
        return songs;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() || value.asText().isBlank() ? null : value.asText();
    }

    private static String largerArtwork(String url) {
        return url == null ? null : url.replace(ARTWORK_100, ARTWORK_300);
    }
}
