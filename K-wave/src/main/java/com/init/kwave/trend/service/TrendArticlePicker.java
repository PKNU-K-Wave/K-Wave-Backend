package com.init.kwave.trend.service;

import com.init.kwave.trend.client.ArticlePageClient;
import com.init.kwave.trend.client.GeminiTrendClient;
import com.init.kwave.trend.client.GeminiTrendClient.ArticleInput;
import com.init.kwave.trend.client.GeminiTrendClient.ArticleJudgment;
import com.init.kwave.trend.client.NaverNewsClient;
import com.init.kwave.trend.client.TrendSignal;
import com.init.kwave.trend.dto.TrendCandidateEvidence;
import com.init.kwave.trend.entity.ArticleReview;
import com.init.kwave.trend.entity.TrendDescriptionVerdict;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

// 유행 아이템의 대표 기사(아이템이 주제이고 왜 유행인지 설명하는 기사)를 고르고, 아이템 설명이 그 기사로 확인되는지 판단한다 (#131).
// 1) 지금 링크·근거 기사·네이버 뉴스 정확도순 검색에서 2) 제목에 이름·검색어가 들어간 기사만 남기고
// 3) 기사 첫 문단까지 읽어 4) Gemini 가 판단한다. 지금 링크가 기준을 통과하면 그대로 고른다.
// Gemini 키가 없거나 호출이 실패하면 UNAVAILABLE 이라 부르는 쪽은 아무것도 바꾸지 않는다
@Slf4j
@Service
@RequiredArgsConstructor
public class TrendArticlePicker {

    // Gemini 에 넘길 기사 최대 수
    static final int MAX_ARTICLES = 8;
    // 검색어 하나당 네이버 뉴스 정확도순 기사 수
    static final int SEARCH_DISPLAY = 20;
    // 검색할 검색어 최대 수 (아이템 이름 + 검색 키워드)
    static final int MAX_QUERIES = 3;
    // 이보다 짧은 검색어는 제목 비교에 쓰지 않는다 (한 글자는 어디에나 들어간다)
    private static final int MIN_KEY_LENGTH = 2;

    private final NaverNewsClient naverNews;
    private final ArticlePageClient pages;
    private final GeminiTrendClient gemini;

    public enum Status { FOUND, NOT_FOUND, UNAVAILABLE }

    public record Request(String name, String category, List<String> keywords, String description,
                          String currentUrl, List<TrendCandidateEvidence> evidence) {
    }

    public record Result(Status status, String url, String title, String reason, TrendDescriptionVerdict verdict,
                         List<String> unsupportedClaims, boolean keptCurrent) {

        public static Result notFound(String reason) {
            return new Result(Status.NOT_FOUND, null, null, reason, null, List.of(), false);
        }

        public static Result unavailable(String reason) {
            return new Result(Status.UNAVAILABLE, null, null, reason, null, List.of(), false);
        }

        public static Result found(String url, String title, String reason, TrendDescriptionVerdict verdict,
                                   List<String> unsupportedClaims, boolean keptCurrent) {
            return new Result(Status.FOUND, url, title, reason, verdict, unsupportedClaims, keptCurrent);
        }

        public boolean found() {
            return status == Status.FOUND;
        }

        public boolean unavailable() {
            return status == Status.UNAVAILABLE;
        }

        public ArticleReview review(LocalDateTime checkedAt) {
            return new ArticleReview(title, reason, verdict, unsupportedClaims, checkedAt);
        }
    }

    private record Article(String url, String title, String summary, String lead) {
    }

    public Result pick(Request request) {
        if (!gemini.isEnabled()) {
            return Result.unavailable("GEMINI_API_KEY 없음");
        }
        List<String> keys = keys(request.name(), request.keywords());
        Map<String, Article> byUrl = new LinkedHashMap<>();

        // 1) 지금 링크 (페이지에서 제목·첫 문단을 읽는다), 근거 기사, 네이버 뉴스 정확도순
        String current = blankToNull(request.currentUrl());
        if (current != null) {
            pages.read(current).ifPresent(page -> byUrl.put(current, new Article(current, page.title(), null, page.lead())));
        }
        for (TrendCandidateEvidence e : request.evidence() == null ? List.<TrendCandidateEvidence>of() : request.evidence()) {
            if (blankToNull(e.url()) != null) {
                byUrl.putIfAbsent(e.url(), new Article(e.url(), e.title(), null, null));
            }
        }
        if (naverNews.isEnabled()) {
            for (String query : queries(request.name(), request.keywords())) {
                try {
                    for (TrendSignal s : naverNews.relevant(query, SEARCH_DISPLAY)) {
                        byUrl.putIfAbsent(s.url(), new Article(s.url(), s.title(), s.summary(), null));
                    }
                } catch (Exception e) {
                    log.warn("대표 기사 검색 실패 '{}': {}", query, e.getMessage());
                }
            }
        }

        // 2) 제목에 이름·검색어가 들어간 기사만, 지금 링크를 맨 앞에 두고 최대 8건
        List<Article> matched = byUrl.values().stream()
                .filter(a -> titleMatches(a.title(), keys))
                .limit(MAX_ARTICLES)
                .toList();
        if (matched.isEmpty()) {
            return Result.notFound("제목에 아이템 이름이나 검색어가 나오는 기사가 없음");
        }

        // 3) 첫 문단 읽기 (지금 링크는 이미 읽음)
        List<ArticleInput> inputs = new ArrayList<>();
        Integer preferredId = null;
        for (int i = 0; i < matched.size(); i++) {
            Article a = matched.get(i);
            String lead = a.lead();
            if (lead == null) {
                lead = pages.read(a.url()).map(ArticlePageClient.Page::lead).orElse(null);
            }
            inputs.add(new ArticleInput(i, a.title(), a.summary(), lead));
            if (a.url().equals(current)) {
                preferredId = i;
            }
        }

        // 4) Gemini 판단
        ArticleJudgment judgment;
        try {
            judgment = gemini.judgeArticles(request.name(), request.category(), request.keywords(), request.description(),
                    inputs, preferredId);
        } catch (Exception e) {
            log.warn("대표 기사 판단 실패 '{}': {}", request.name(), e.getMessage());
            return Result.unavailable("Gemini 판단 실패: " + e.getMessage());
        }
        if (judgment.mainId() == null) {
            return Result.notFound(judgment.reason() == null ? "유행을 설명하는 기사가 없음" : judgment.reason());
        }
        Article main = matched.get(judgment.mainId());
        return new Result(Status.FOUND, main.url(), main.title(), judgment.reason(), judgment.verdict(),
                judgment.unsupportedClaims(), main.url().equals(current));
    }

    /** 제목에 아이템 이름이나 검색어가 들어가는지 (공백·대소문자 무시) **/
    static boolean titleMatches(String title, List<String> keys) {
        if (title == null || title.isBlank()) {
            return false;
        }
        String normalized = normalize(title);
        return keys.stream().anyMatch(normalized::contains);
    }

    /** 수집 단계에서도 쓰는 비교 기준: 아이템 이름과 검색 키워드 (정규화, 두 글자 이상) **/
    static List<String> keys(String name, List<String> keywords) {
        Set<String> keys = new LinkedHashSet<>();
        keys.add(normalize(name));
        if (keywords != null) {
            keywords.forEach(k -> keys.add(normalize(k)));
        }
        return keys.stream().filter(k -> k.length() >= MIN_KEY_LENGTH).toList();
    }

    // 아이템 이름 + 이름과 다른 검색 키워드, 최대 3개
    private static List<String> queries(String name, List<String> keywords) {
        Set<String> queries = new LinkedHashSet<>();
        queries.add(name.trim());
        if (keywords != null) {
            keywords.stream().map(String::trim).filter(k -> !k.isEmpty())
                    .filter(k -> !normalize(k).equals(normalize(name)))
                    .forEach(queries::add);
        }
        return queries.stream().limit(MAX_QUERIES).toList();
    }

    static String normalize(String value) {
        return value == null ? "" : value.replaceAll("[\\s\"'‘’“”·]", "").toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
