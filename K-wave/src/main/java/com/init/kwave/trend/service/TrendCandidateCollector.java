package com.init.kwave.trend.service;

import com.init.kwave.trend.client.GeminiTrendClient;
import com.init.kwave.trend.client.GeminiTrendClient.CandidateDraft;
import com.init.kwave.trend.client.GoogleTrendsRssClient;
import com.init.kwave.trend.client.NaverNewsClient;
import com.init.kwave.trend.client.TrendSignal;
import com.init.kwave.trend.client.WikimediaImageClient;
import com.init.kwave.trend.client.WikimediaImageClient.Image;
import com.init.kwave.trend.dto.TrendCandidateCollectResult;
import com.init.kwave.trend.dto.TrendCandidateEvidence;
import com.init.kwave.trend.entity.TrendItemCategory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// 매일 뉴스·인기 검색어를 모아 Gemini 로 유행 아이템 후보를 추리고(관리자 판단 기록을 예시로 승인 추천까지) 저장한다.
// 근거 기사에 이름이 안 나오는 후보는 버리고, 대기 후보마다 대표 기사를 고른 뒤 자동 승인한다 (#131).
// 한 재료가 실패해도 나머지로 계속하고, Gemini 키가 없으면 아무것도 하지 않는다
@Slf4j
@Service
public class TrendCandidateCollector {

    // 유행 기사가 잘 걸리는 검색어
    static final List<String> NEWS_KEYWORDS = List.of("웨이팅", "오픈런", "품절 대란", "챌린지", "유행", "인기템", "팝업스토어", "MZ 열풍");
    static final int NEWS_PER_KEYWORD = 20;
    static final List<String> IMAGE_CATEGORIES = List.of(TrendItemCategory.FOOD.name(), TrendItemCategory.ITEM.name());

    private final GoogleTrendsRssClient googleTrends;
    private final NaverNewsClient naverNews;
    private final GeminiTrendClient gemini;
    private final WikimediaImageClient wikimedia;
    private final TrendCandidateWriter writer;
    private final TrendSearchScorer scorer;
    private final TrendCandidateAutoApprover autoApprover;
    private final TrendCandidateArticleReviewer articleReviewer;
    private final Clock clock;

    public TrendCandidateCollector(GoogleTrendsRssClient googleTrends, NaverNewsClient naverNews, GeminiTrendClient gemini,
                                   WikimediaImageClient wikimedia, TrendCandidateWriter writer, TrendSearchScorer scorer,
                                   TrendCandidateAutoApprover autoApprover, TrendCandidateArticleReviewer articleReviewer,
                                   Clock trendClock) {
        this.googleTrends = googleTrends;
        this.naverNews = naverNews;
        this.gemini = gemini;
        this.wikimedia = wikimedia;
        this.writer = writer;
        this.scorer = scorer;
        this.autoApprover = autoApprover;
        this.articleReviewer = articleReviewer;
        this.clock = trendClock;
    }

    public TrendCandidateCollectResult collect() {
        if (!gemini.isEnabled()) {
            return TrendCandidateCollectResult.disabled();
        }
        List<String> errors = new ArrayList<>();
        List<TrendSignal> signals = gatherSignals(errors);
        if (signals.isEmpty()) {
            return new TrendCandidateCollectResult(true, 0, 0, 0, 0, 0, 0, 0, List.of(), errors);
        }
        List<CandidateDraft> drafts;
        try {
            TrendCandidateWriter.KnownNames known = writer.knownNames();
            drafts = gemini.classify(signals, known.skip(), known.pending(), known.history());
        } catch (Exception e) {
            log.warn("유행 후보 분류 실패: {}", GeminiTrendClient.describe(e));
            errors.add("gemini: " + GeminiTrendClient.describe(e));
            return new TrendCandidateCollectResult(true, signals.size(), 0, 0, 0, 0, 0, 0, List.of(), errors);
        }
        LocalDate today = LocalDate.now(clock);
        int created = 0, updated = 0, skipped = 0, lowSearch = 0, noEvidence = 0;
        for (CandidateDraft draft : drafts) {
            // 근거 기사 제목·요약에 이름이나 검색어가 하나도 안 나오면 버린다 (다른 기사를 보고 설명을 지어낸 후보, #131)
            if (!hasMatchingEvidence(draft, signals)) {
                noEvidence++;
                continue;
            }
            TrendCandidateWriter.Known known = writer.known(draft.name());
            if (known == TrendCandidateWriter.Known.ITEM) {
                skipped++;
                continue;
            }
            // 검색량 점수: 새 후보가 기준 미달이면 저장하지 않는다. 못 구하면(장애·키 없음) 저장하고 점수는 비운다
            Optional<Double> score = scorer.score(draft.name(), draft.searchKeywords());
            if (known == TrendCandidateWriter.Known.NEW && score.isPresent() && !TrendSearchScorer.passes(score.get())) {
                lowSearch++;
                continue;
            }
            List<TrendCandidateEvidence> evidence = draft.evidenceIds().stream()
                    .map(signals::get)
                    .map(s -> new TrendCandidateEvidence(s.source(), s.title(), s.url()))
                    .toList();
            Optional<Image> image = known == TrendCandidateWriter.Known.NEW ? findImage(draft, errors) : Optional.empty();
            switch (writer.save(draft, evidence, image, score.orElse(null), today)) {
                case CREATED -> created++;
                case UPDATED -> updated++;
                case SKIPPED_EXISTING -> skipped++;
                case SKIPPED_INVALID -> errors.add("분류 오류: " + draft.name() + " (" + draft.category() + ")");
            }
        }
        // 대기 후보마다 대표 기사를 고르고 설명을 대조한 뒤, 조건을 모두 만족하는 대기 후보를 자동 승인한다
        TrendCandidateArticleReviewer.ReviewSummary articles = articleReviewer.reviewPending(errors);
        log.info("대기 후보 대표 기사 판단: {}", articles);
        List<String> autoApproved = autoApprover.run(errors);
        TrendCandidateCollectResult result = new TrendCandidateCollectResult(true, signals.size(), drafts.size(),
                created, updated, skipped, lowSearch, noEvidence, autoApproved, errors);
        log.info("유행 후보 수집: {}", result);
        return result;
    }

    // 링크(없으면 제목)가 같은 재료는 하나만 남긴다
    private List<TrendSignal> gatherSignals(List<String> errors) {
        Map<String, TrendSignal> byKey = new LinkedHashMap<>();
        try {
            googleTrends.fetchKorea().forEach(s -> byKey.putIfAbsent(key(s), s));
        } catch (Exception e) {
            errors.add("google: " + e.getMessage());
        }
        if (naverNews.isEnabled()) {
            for (String keyword : NEWS_KEYWORDS) {
                try {
                    naverNews.latest(keyword, NEWS_PER_KEYWORD).forEach(s -> byKey.putIfAbsent(key(s), s));
                } catch (Exception e) {
                    errors.add("naver '" + keyword + "': " + e.getMessage());
                }
            }
        } else {
            errors.add("네이버 키 없음, 뉴스 건너뜀");
        }
        return new ArrayList<>(byKey.values());
    }

    // 일반 사진으로 보여 줄 수 있는 음식·아이템만 자동으로 찾는다. 장소·밈은 엉뚱한 사진(남대문 가게에 아이 사진 등)이
    // 붙었고, 인물은 초상권 문제가 있어 찾지 않는다 (2026-11-18 실제 수집 결과 기준)
    private Optional<Image> findImage(CandidateDraft draft, List<String> errors) {
        if (!IMAGE_CATEGORIES.contains(draft.category().trim().toUpperCase(java.util.Locale.ROOT)) || draft.imageQuery() == null) {
            return Optional.empty();
        }
        try {
            return wikimedia.findFirstFree(draft.imageQuery());
        } catch (Exception e) {
            errors.add("wikimedia '" + draft.name() + "': " + e.getMessage());
            return Optional.empty();
        }
    }

    // 근거 재료 중 하나라도 제목·요약에 이름이나 검색어가 나오는지
    static boolean hasMatchingEvidence(CandidateDraft draft, List<TrendSignal> signals) {
        List<String> keys = TrendArticlePicker.keys(draft.name(), draft.searchKeywords());
        return draft.evidenceIds().stream()
                .map(signals::get)
                .anyMatch(s -> TrendArticlePicker.titleMatches(s.title() + " " + (s.summary() == null ? "" : s.summary()), keys));
    }

    private static String key(TrendSignal s) {
        return s.url() == null || s.url().isBlank() ? "title:" + s.title() : s.url();
    }
}
