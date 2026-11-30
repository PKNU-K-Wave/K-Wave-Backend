package com.init.kwave.trend.service;

import com.init.kwave.trend.client.ArticlePageClient;
import com.init.kwave.trend.client.GeminiQuotaExceededException;
import com.init.kwave.trend.client.GeminiTrendClient;
import com.init.kwave.trend.client.GeminiTrendClient.ArticleInput;
import com.init.kwave.trend.client.GeminiTrendClient.ArticleJudgment;
import com.init.kwave.trend.client.GeminiTrendClient.JudgeEntry;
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
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

// 유행 아이템의 대표 기사(아이템이 주제이고 왜 유행인지 설명하는 기사)를 고르고, 아이템 설명이 그 기사로 확인되는지 판단한다 (#131).
// 1) 지금 링크·근거 기사·네이버 뉴스 정확도순 검색에서 2) 제목·요약·첫 문단에 이름·검색어가 나오는 기사만 남기고
// 3) 기사 첫 문단까지 읽어 4) Gemini 가 판단한다. 지금 링크가 기준을 통과하면 그대로 고른다.
// Gemini 무료 등급은 하루 요청 수가 적어(모델당 20번) 여러 아이템을 한 번에 묻고, 하루 한도를 다 쓰면 남은 아이템은 묻지 않는다.
// 판단을 못 했으면(키 없음·호출 실패·한도 초과) UNAVAILABLE 이라 부르는 쪽은 아무것도 바꾸지 않는다
@Slf4j
@Service
@RequiredArgsConstructor
public class TrendArticlePicker {

    // 아이템 하나당 Gemini 에 넘길 기사 최대 수
    static final int MAX_ARTICLES = 8;
    // 한 번의 Gemini 호출에 묶는 아이템 수
    static final int BATCH_SIZE = 8;
    // 검색어 하나당 네이버 뉴스 정확도순 기사 수
    static final int SEARCH_DISPLAY = 20;
    // 검색할 검색어 최대 수 (아이템 이름 + 검색 키워드)
    static final int MAX_QUERIES = 3;
    // Gemini 판단 시도 횟수 (응답 지연·일시 오류 대비, 하루 한도 초과는 다시 시도하지 않음)
    static final int JUDGE_ATTEMPTS = 2;
    // 이보다 짧은 검색어는 이름 비교에 쓰지 않는다 (한 글자는 어디에나 들어간다)
    private static final int MIN_KEY_LENGTH = 2;
    private static final String QUOTA_EXCEEDED = "Gemini 하루 한도 초과";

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

    private record Article(String url, String title, String summary, String lead, boolean current) {
    }

    // Gemini 판단을 기다리는 아이템 (기사 목록과 지금 링크 위치)
    private record Prepared(Request request, List<Article> articles, Integer preferredId) {
    }

    // 한 묶음의 판단 결과. 못 했으면 judgments 가 null 이고 failure 에 이유
    private record BatchOutcome(Map<String, ArticleJudgment> judgments, String failure) {
    }

    public Result pick(Request request) {
        return pickAll(List.of(request)).get(0);
    }

    /** 여러 아이템의 대표 기사를 고른다. 기사 모으기는 아이템마다, Gemini 판단은 BATCH_SIZE 개씩 묶어서. 결과는 입력 순서대로 **/
    public List<Result> pickAll(List<Request> requests) {
        Result[] results = new Result[requests.size()];
        if (!gemini.isEnabled()) {
            Arrays.fill(results, Result.unavailable("GEMINI_API_KEY 없음"));
            return List.of(results);
        }
        if (gemini.quotaExhausted()) {
            Arrays.fill(results, Result.unavailable(QUOTA_EXCEEDED));
            return List.of(results);
        }
        Map<Integer, Prepared> waiting = new LinkedHashMap<>();
        for (int i = 0; i < requests.size(); i++) {
            Prepared prepared = prepare(requests.get(i));
            if (prepared.articles().isEmpty()) {
                results[i] = Result.notFound("아이템 이름이나 검색어가 나오는 기사가 없음");
            } else {
                waiting.put(i, prepared);
            }
        }
        List<Integer> order = new ArrayList<>(waiting.keySet());
        for (int from = 0; from < order.size(); from += BATCH_SIZE) {
            List<Integer> batch = order.subList(from, Math.min(from + BATCH_SIZE, order.size()));
            BatchOutcome outcome = judge(batch, waiting);
            for (Integer index : batch) {
                ArticleJudgment judgment = outcome.judgments() == null ? null : outcome.judgments().get(String.valueOf(index));
                results[index] = judgment != null ? interpret(waiting.get(index), judgment)
                        : Result.unavailable(outcome.failure() != null ? outcome.failure() : "Gemini 응답에 이 아이템이 없음");
            }
        }
        return List.of(results);
    }

    // 한 묶음을 판단한다. 실패하면 한 번 다시 시도하고, 하루 한도 초과면 다시 시도하지 않는다
    private BatchOutcome judge(List<Integer> batch, Map<Integer, Prepared> waiting) {
        if (gemini.quotaExhausted()) {
            return new BatchOutcome(null, QUOTA_EXCEEDED);
        }
        List<JudgeEntry> entries = new ArrayList<>();
        for (Integer index : batch) {
            Prepared p = waiting.get(index);
            List<ArticleInput> inputs = new ArrayList<>();
            for (int i = 0; i < p.articles().size(); i++) {
                Article a = p.articles().get(i);
                inputs.add(new ArticleInput(i, a.title(), a.summary(), a.lead()));
            }
            entries.add(new JudgeEntry(String.valueOf(index), p.request().name(), p.request().category(),
                    p.request().keywords(), p.request().description(), inputs, p.preferredId()));
        }
        String failure = null;
        for (int attempt = 1; attempt <= JUDGE_ATTEMPTS; attempt++) {
            try {
                return new BatchOutcome(gemini.judgeArticles(entries), null);
            } catch (GeminiQuotaExceededException e) {
                log.warn("대표 기사 판단 중단: {}", e.getMessage());
                return new BatchOutcome(null, QUOTA_EXCEEDED);
            } catch (Exception e) {
                failure = "Gemini 판단 실패: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
                log.warn("대표 기사 판단 실패 ({}개, {}회째): {}", entries.size(), attempt, failure);
            }
        }
        return new BatchOutcome(null, failure);
    }

    private static Result interpret(Prepared p, ArticleJudgment judgment) {
        if (judgment.mainId() == null) {
            return Result.notFound(judgment.reason() == null ? "유행을 설명하는 기사가 없음" : judgment.reason());
        }
        Article main = p.articles().get(judgment.mainId());
        return Result.found(main.url(), main.title(), judgment.reason(), judgment.verdict(), judgment.unsupportedClaims(),
                main.current());
    }

    // 1) 기사 모으기 2) 이름이 나오는 기사만 3) 첫 문단 읽기
    private Prepared prepare(Request request) {
        List<String> keys = keys(request.name(), request.keywords());
        Map<String, Article> byUrl = new LinkedHashMap<>();

        // 지금 링크 (페이지에서 제목·첫 문단을 읽는다), 근거 기사, 네이버 뉴스 정확도순
        String current = blankToNull(request.currentUrl());
        if (current != null) {
            pages.read(current).ifPresent(page -> byUrl.put(current, new Article(current, page.title(), null, page.lead(), true)));
        }
        for (TrendCandidateEvidence e : request.evidence() == null ? List.<TrendCandidateEvidence>of() : request.evidence()) {
            if (blankToNull(e.url()) != null) {
                byUrl.putIfAbsent(e.url(), new Article(e.url(), e.title(), null, null, false));
            }
        }
        if (naverNews.isEnabled()) {
            for (String query : queries(request.name(), request.keywords())) {
                try {
                    for (TrendSignal s : naverNews.relevant(query, SEARCH_DISPLAY)) {
                        byUrl.putIfAbsent(s.url(), new Article(s.url(), s.title(), s.summary(), null, false));
                    }
                } catch (Exception e) {
                    log.warn("대표 기사 검색 실패 '{}': {}", query, e.getMessage());
                }
            }
        }

        // 제목·검색 요약·첫 문단 어디에든 이름·검색어가 나오는 기사만, 지금 링크를 맨 앞에 두고 최대 8건.
        // 제목에 브랜드 이름이 없는 좋은 기사("찹쌀떡 오픈런…")도 남기고, 기사의 주제인지는 Gemini 가 가린다.
        // 지금 링크는 사람이 고른 링크라 이름 표기가 달라도(영문 기사 등) 항상 판단에 넣는다
        List<Article> matched = byUrl.values().stream()
                .filter(a -> a.current() || titleMatches(String.join(" ", nullToEmpty(a.title()), nullToEmpty(a.summary()),
                        nullToEmpty(a.lead())), keys))
                .limit(MAX_ARTICLES)
                .toList();

        // 첫 문단 읽기 (지금 링크는 이미 읽음)
        List<Article> withLead = new ArrayList<>();
        Integer preferredId = null;
        for (int i = 0; i < matched.size(); i++) {
            Article a = matched.get(i);
            String lead = a.lead() != null ? a.lead() : pages.read(a.url()).map(ArticlePageClient.Page::lead).orElse(null);
            withLead.add(new Article(a.url(), a.title(), a.summary(), lead, a.current()));
            if (a.current()) {
                preferredId = i;
            }
        }
        return new Prepared(request, withLead, preferredId);
    }

    /** 이름 비교: 아이템 이름이나 검색어가 들어가는지 (공백·따옴표·대소문자 무시) **/
    static boolean titleMatches(String text, List<String> keys) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String normalized = normalize(text);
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

    /** 검색 키워드에 로마자 이름을 덧붙인다 (영문 기사 제목도 이름 비교에 걸리게, 이미 있으면 그대로) **/
    public static List<String> withRomanized(List<String> keywords, String nameRomanized) {
        List<String> result = new ArrayList<>(keywords == null ? List.of() : keywords);
        if (nameRomanized != null && !nameRomanized.isBlank()
                && result.stream().noneMatch(k -> normalize(k).equals(normalize(nameRomanized)))) {
            result.add(nameRomanized.trim());
        }
        return result;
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

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
