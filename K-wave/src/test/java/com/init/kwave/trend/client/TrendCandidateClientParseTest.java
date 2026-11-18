package com.init.kwave.trend.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.trend.client.GeminiTrendClient.CandidateDraft;
import com.init.kwave.trend.client.GeminiTrendClient.TranslationDraft;
import com.init.kwave.trend.client.WikimediaImageClient.Image;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// 후보 수집용 외부 응답 파싱 (2026-11-18 실제 응답에서 줄인 샘플)
class TrendCandidateClientParseTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void 구글_인기_검색어는_검색어마다_첫_관련_기사를_붙인다() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <rss xmlns:ht="https://trends.google.com/trending/rss" version="2.0"><channel>
                  <item><title>치이카와</title><ht:approx_traffic>2000+</ht:approx_traffic>
                    <ht:news_item><ht:news_item_title>극장판 치이카와 300만</ht:news_item_title>
                      <ht:news_item_url>https://news.example/1</ht:news_item_url></ht:news_item>
                    <ht:news_item><ht:news_item_title>두 번째</ht:news_item_title></ht:news_item></item>
                  <item><title>뉴스 없음</title></item>
                </channel></rss>""";

        List<TrendSignal> signals = GoogleTrendsRssClient.parse(xml.getBytes(StandardCharsets.UTF_8));

        assertThat(signals).containsExactly(
                new TrendSignal(TrendSignal.GOOGLE_TRENDS, "치이카와", "극장판 치이카와 300만", null, "https://news.example/1"),
                new TrendSignal(TrendSignal.GOOGLE_TRENDS, "뉴스 없음", "뉴스 없음", null, null));
    }

    @Test
    void 네이버_뉴스는_강조_태그와_엔티티를_지우고_원문_링크를_쓴다() throws Exception {
        var root = mapper.readTree("""
                {"items":[
                  {"title":"&quot;<b>오픈런</b>&quot; 찹쌀떡","description":"줄 &amp; 대기","originallink":"https://orig/1","link":"https://naver/1"},
                  {"title":"원문 없음","description":"","originallink":"","link":"https://naver/2"}]}""");

        List<TrendSignal> signals = NaverNewsClient.parse("오픈런", root);

        assertThat(signals).containsExactly(
                new TrendSignal(TrendSignal.NAVER_NEWS, "오픈런", "\"오픈런\" 찹쌀떡", "줄 & 대기", "https://orig/1"),
                new TrendSignal(TrendSignal.NAVER_NEWS, "오픈런", "원문 없음", "", "https://naver/2"));
    }

    @Test
    void Gemini_분류는_근거가_없거나_범위_밖인_후보를_뺀다() throws Exception {
        var array = mapper.readTree("""
                [{"name":"치이카와","category":"ITEM","search_keywords":["치이카와","먼작귀"],"description":"설명",
                  "example":"예문","evidence_ids":[0, 7, 1]},
                 {"name":"키워드없음","category":"FOOD","search_keywords":[],"evidence_ids":[1]},
                 {"name":"근거없음","category":"FOOD","evidence_ids":[9]},
                 {"name":"","category":"FOOD","evidence_ids":[0]}]""");

        List<CandidateDraft> drafts = GeminiTrendClient.parseDrafts(array, 2);

        assertThat(drafts).extracting(CandidateDraft::name).containsExactly("치이카와", "키워드없음");
        assertThat(drafts.get(0).evidenceIds()).containsExactly(0, 1);
        assertThat(drafts.get(0).imageQuery()).isNull();
        // 검색어가 없으면 이름을 검색어로
        assertThat(drafts.get(1).searchKeywords()).containsExactly("키워드없음");
    }

    @Test
    void Gemini_번역에_한글이_남은_언어는_뺀다() throws Exception {
        var root = mapper.readTree("""
                {"en":{"name":"Chiikawa","description":"A character","example_meaning":"I saw it"},
                 "ja":{"name":"ちいかわ","description":"치이카와 キャラクター","example_meaning":"見た"},
                 "zh":{"name":"吉伊卡哇","description":"","example_meaning":""}}""");

        Map<String, TranslationDraft> translations = GeminiTrendClient.parseTranslations(root);

        assertThat(translations).containsOnlyKeys("en", "zh");
        assertThat(translations.get("zh")).isEqualTo(new TranslationDraft("吉伊卡哇", null, null));
    }

    @Test
    void 위키미디어는_검색_순서대로_자유_라이선스만_남기고_추적용_쿼리를_뗀다() throws Exception {
        var root = mapper.readTree("""
                {"query":{"pages":{
                  "1":{"index":2,"title":"File:B.jpg","imageinfo":[{"thumburl":"https://up/b.jpg?utm_source=x",
                       "descriptionurl":"https://c/B","extmetadata":{"LicenseShortName":{"value":"CC0"},"Artist":{"value":"<a href='x'>Bob</a>"}}}]},
                  "2":{"index":1,"title":"File:A.jpg","imageinfo":[{"thumburl":"https://up/a.jpg",
                       "descriptionurl":"https://c/A","extmetadata":{"LicenseShortName":{"value":"CC BY-SA 4.0"},"Artist":{"value":"Ann"}}}]},
                  "3":{"index":0,"title":"File:NC.jpg","imageinfo":[{"thumburl":"https://up/nc.jpg",
                       "extmetadata":{"LicenseShortName":{"value":"CC BY-NC 2.0"}}}]},
                  "4":{"index":3,"title":"File:Fair.jpg","imageinfo":[{"thumburl":"https://up/f.jpg",
                       "extmetadata":{"LicenseShortName":{"value":"Fair use"}}}]}}}}""");

        List<Image> images = WikimediaImageClient.parse(root);

        assertThat(images).containsExactly(
                new Image("File:A.jpg", "https://up/a.jpg", "Ann", "CC BY-SA 4.0", "https://c/A"),
                new Image("File:B.jpg", "https://up/b.jpg", "Bob", "CC0", "https://c/B"));
    }
}
