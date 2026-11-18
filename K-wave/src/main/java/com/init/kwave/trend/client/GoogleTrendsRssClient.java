package com.init.kwave.trend.client;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

// Google 한국 실시간 인기 검색어 RSS (키 없음). 검색어마다 관련 기사 제목이 붙어 온다
@Component
public class GoogleTrendsRssClient {

    private static final String KOREA_RSS = "https://trends.google.com/trending/rss?geo=KR";
    private static final String NS = "https://trends.google.com/trending/rss";

    private final RestClient client;

    public GoogleTrendsRssClient() {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NORMAL).build());
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.client = RestClient.builder().requestFactory(factory).build();
    }

    public List<TrendSignal> fetchKorea() {
        byte[] body = client.get().uri(KOREA_RSS).header("User-Agent", "Mozilla/5.0").retrieve().body(byte[].class);
        return parse(body);
    }

    /** item 마다 검색어 하나, 첫 관련 기사 제목·링크를 붙인다 **/
    public static List<TrendSignal> parse(byte[] xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
            NodeList items = document.getElementsByTagName("item");
            List<TrendSignal> signals = new ArrayList<>();
            for (int i = 0; i < items.getLength(); i++) {
                Element item = (Element) items.item(i);
                String keyword = text(item, null, "title");
                NodeList news = item.getElementsByTagNameNS(NS, "news_item");
                String newsTitle = null, newsUrl = null;
                if (news.getLength() > 0) {
                    Element first = (Element) news.item(0);
                    newsTitle = text(first, NS, "news_item_title");
                    newsUrl = text(first, NS, "news_item_url");
                }
                if (keyword != null) {
                    signals.add(new TrendSignal(TrendSignal.GOOGLE_TRENDS, keyword, newsTitle == null ? keyword : newsTitle,
                            null, newsUrl));
                }
            }
            return signals;
        } catch (Exception e) {
            throw new IllegalStateException("Google 인기 검색어 RSS 를 읽지 못했습니다", e);
        }
    }

    private static String text(Element parent, String namespace, String tag) {
        NodeList nodes = namespace == null ? parent.getElementsByTagName(tag) : parent.getElementsByTagNameNS(namespace, tag);
        if (nodes.getLength() == 0) {
            return null;
        }
        String value = nodes.item(0).getTextContent();
        return value == null || value.isBlank() ? null : value.trim();
    }
}
