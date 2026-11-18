package com.init.kwave.trend.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

// 위키미디어 공용에서 자유 라이선스(CC0·Public domain·CC BY·CC BY-SA) 이미지를 찾는다 (scripts/find_trend_images.py 와 같은 기준)
@Component
public class WikimediaImageClient {

    private static final String API = "https://commons.wikimedia.org/w/api.php";
    // Wikimedia 는 식별 가능한 User-Agent 를 요구한다 (개인 정보는 넣지 않는다)
    private static final String USER_AGENT = "KWaveTrendImageFinder/1.0 (K-culture curation app; https://github.com/PKNU-K-Wave)";
    private static final Pattern FREE_LICENSE = Pattern.compile("^(cc0|public domain|pd|cc by(-sa)? [\\d.]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern NON_FREE = Pattern.compile("\\b(nc|nd)\\b", Pattern.CASE_INSENSITIVE);

    public record Image(String title, String url, String author, String license, String pageUrl) {
    }

    private final ObjectMapper mapper;
    private final RestClient client;

    @Autowired
    public WikimediaImageClient(ObjectMapper mapper) {
        this.mapper = mapper;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.client = RestClient.builder().requestFactory(factory).build();
    }

    /** 검색 결과 중 첫 번째 자유 라이선스 이미지 **/
    public Optional<Image> findFirstFree(String query) {
        if (query == null || query.isBlank()) {
            return Optional.empty();
        }
        String body = client.get()
                .uri(API + "?action=query&format=json&generator=search&gsrnamespace=6&gsrlimit=10"
                        + "&gsrsearch={q}&prop=imageinfo&iiprop=url|extmetadata&iiurlwidth=640", query + " filetype:bitmap")
                .header("User-Agent", USER_AGENT)
                .retrieve().body(String.class);
        try {
            return parse(mapper.readTree(body)).stream().findFirst();
        } catch (Exception e) {
            throw new IllegalStateException("위키미디어 응답을 읽지 못했습니다", e);
        }
    }

    /** 검색 순서대로 자유 라이선스 이미지만. 썸네일 주소의 추적용 쿼리는 뗀다 **/
    public static List<Image> parse(JsonNode root) {
        List<JsonNode> pages = new ArrayList<>();
        root.path("query").path("pages").forEach(pages::add);
        pages.sort(Comparator.comparingInt(p -> p.path("index").asInt()));
        List<Image> images = new ArrayList<>();
        for (JsonNode page : pages) {
            JsonNode info = page.path("imageinfo").path(0);
            JsonNode meta = info.path("extmetadata");
            String license = plain(meta.path("LicenseShortName").path("value").asText(""));
            if (!FREE_LICENSE.matcher(license).find() || NON_FREE.matcher(license.toLowerCase(Locale.ROOT)).find()) {
                continue;
            }
            String url = info.path("thumburl").asText(info.path("url").asText(""));
            String author = plain(meta.path("Artist").path("value").asText(""));
            images.add(new Image(page.path("title").asText(), url.split("\\?")[0], author.isEmpty() ? "unknown" : author,
                    license, info.path("descriptionurl").asText()));
        }
        return images;
    }

    private static String plain(String html) {
        return HtmlUtils.htmlUnescape(html.replaceAll("<[^>]+>", "")).replaceAll("\\s+", " ").trim();
    }
}
