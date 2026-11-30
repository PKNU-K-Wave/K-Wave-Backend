package com.init.kwave.trend.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// 기사 페이지에서 제목과 대표 설명(og:description, 보통 기사 첫 문단)만 읽는다 (#131).
// 본문 전체는 언론사마다 구조가 달라 읽지 않는다. 실패하면 비워서 부르는 쪽이 제목·검색 요약만으로 판단한다
@Slf4j
@Component
public class ArticlePageClient {

    // 앞부분만 읽는다 (meta 태그는 head 에 있다)
    private static final int MAX_BYTES = 400_000;
    private static final int MAX_LEAD = 600;
    private static final Pattern CHARSET = Pattern.compile("charset=[\"']?([\\w-]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TITLE_TAG = Pattern.compile("<title[^>]*>(.*?)</title>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    public record Page(String title, String lead) {
    }

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public Optional<Page> read(String url) {
        if (!fetchable(url)) {
            return Optional.empty();
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    // 일부 언론사가 봇 표시 요청을 막아 일반 브라우저 표기로 보낸다 (meta 태그만 읽음)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36")
                    .header("Accept-Language", "ko-KR,ko;q=0.9,en;q=0.8")
                    .header("Accept", "text/html")
                    .GET().build();
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() / 100 != 2) {
                return Optional.empty();
            }
            byte[] raw;
            try (InputStream in = response.body()) {
                raw = in.readNBytes(MAX_BYTES);
            }
            return Optional.of(parse(decode(raw, response.headers().firstValue("Content-Type").orElse(""))));
        } catch (Exception e) {
            log.debug("기사 페이지 읽기 실패 {}: {}", url, e.getMessage());
            return Optional.empty();
        }
    }

    /** HTML 에서 og:title(없으면 title 태그)과 og:description(없으면 description)을 꺼낸다 **/
    public static Page parse(String html) {
        String title = meta(html, "og:title");
        if (title == null) {
            Matcher m = TITLE_TAG.matcher(html);
            title = m.find() ? clean(m.group(1)) : null;
        }
        String lead = meta(html, "og:description");
        if (lead == null) {
            lead = meta(html, "description");
        }
        if (lead != null && lead.length() > MAX_LEAD) {
            lead = lead.substring(0, MAX_LEAD);
        }
        return new Page(title, lead);
    }

    private static String meta(String html, String name) {
        String quoted = Pattern.quote(name);
        for (Pattern p : new Pattern[]{
                Pattern.compile("<meta[^>]+(?:property|name)=[\"']" + quoted + "[\"'][^>]*content=[\"']([^\"']*)", Pattern.CASE_INSENSITIVE),
                Pattern.compile("<meta[^>]+content=[\"']([^\"']*)[\"'][^>]*(?:property|name)=[\"']" + quoted + "[\"']", Pattern.CASE_INSENSITIVE)}) {
            Matcher m = p.matcher(html);
            if (m.find()) {
                String value = clean(m.group(1));
                if (!value.isEmpty()) {
                    return value;
                }
            }
        }
        return null;
    }

    private static String clean(String value) {
        return HtmlUtils.htmlUnescape(value.replaceAll("<[^>]+>", " ")).replaceAll("\\s+", " ").trim();
    }

    private static String decode(byte[] raw, String contentType) {
        Matcher header = CHARSET.matcher(contentType);
        String name = header.find() ? header.group(1) : null;
        if (name == null) {
            Matcher inPage = CHARSET.matcher(new String(raw, 0, Math.min(raw.length, 4000), StandardCharsets.ISO_8859_1));
            name = inPage.find() ? inPage.group(1) : "UTF-8";
        }
        try {
            return new String(raw, Charset.forName(name));
        } catch (Exception e) {
            return new String(raw, StandardCharsets.UTF_8);
        }
    }

    // http/https 이고 내부 주소(localhost·사설망)가 아닌 것만 읽는다
    public static boolean fetchable(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(url.trim());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https") || uri.getHost() == null || uri.getUserInfo() != null) {
                return false;
            }
            for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
                if (address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                        || address.isAnyLocalAddress()) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
