package com.init.kwave.trend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.trend.client.ArticlePageClient;
import com.init.kwave.trend.client.GeminiTrendClient;
import com.init.kwave.trend.client.GeminiTrendClient.ArticleJudgment;
import com.init.kwave.trend.client.GeminiTrendClient.CandidateDraft;
import com.init.kwave.trend.client.TrendSignal;
import com.init.kwave.trend.dto.TrendCandidateApproveRequest;
import com.init.kwave.trend.dto.TrendCandidateApproveResult;
import com.init.kwave.trend.dto.TrendItemCheckResult;
import com.init.kwave.trend.entity.ArticleReview;
import com.init.kwave.trend.entity.TrendAiConfidence;
import com.init.kwave.trend.entity.TrendAiRecommendation;
import com.init.kwave.trend.entity.TrendDescriptionVerdict;
import com.init.kwave.trend.entity.TrendItemCandidate;
import com.init.kwave.trend.entity.TrendItemCategory;
import com.init.kwave.trend.entity.TrendItemCheckLog.Outcome;
import com.init.kwave.trend.entity.TrendRejectReason;
import com.init.kwave.trend.service.TrendItemArticleWriter.ItemSnapshot;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// #131 규칙: Gemini 판단 읽기, 기사 페이지 읽기, 수집 단계 근거 검사, 자동 승인 조건 4, 관리자 승인 시 거절, 공개 아이템 점검
class TrendArticleRulesTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneId.of("Asia/Seoul"));
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void 판단_응답은_두_기준을_모두_통과한_기사만_대표_기사로_인정한다() throws Exception {
        ArticleJudgment ok = GeminiTrendClient.parseJudgment(mapper.readTree("""
                {"articles":[{"id":0,"about_item":true,"explains_trend":false},{"id":1,"about_item":true,"explains_trend":true},
                 {"id":9,"about_item":true,"explains_trend":true}],
                 "main_article_id":1,"reason":"오픈런 기사","description_verdict":"PARTIAL","unsupported_claims":["미니 트리"," "]}
                """), Set.of(0, 1));
        assertThat(ok.qualified()).containsExactly(1);
        assertThat(ok.mainId()).isEqualTo(1);
        assertThat(ok.verdict()).isEqualTo(TrendDescriptionVerdict.PARTIAL);
        assertThat(ok.unsupportedClaims()).containsExactly("미니 트리");

        // 대표 기사로 고른 기사가 기준을 통과하지 못했으면 대표 기사 없음, 설명 판정도 없음
        ArticleJudgment none = GeminiTrendClient.parseJudgment(mapper.readTree("""
                {"articles":[{"id":0,"about_item":false,"explains_trend":true}],"main_article_id":0,
                 "reason":"목록형 기사","description_verdict":"SUPPORTED","unsupported_claims":[]}
                """), Set.of(0));
        assertThat(none.mainId()).isNull();
        assertThat(none.verdict()).isNull();

        // 판정 값이 이상하면 확인 안 된 것으로 본다
        ArticleJudgment odd = GeminiTrendClient.parseJudgment(mapper.readTree("""
                {"articles":[{"id":0,"about_item":true,"explains_trend":true}],"main_article_id":0,"description_verdict":"MAYBE"}
                """), Set.of(0));
        assertThat(odd.verdict()).isEqualTo(TrendDescriptionVerdict.UNSUPPORTED);
    }

    @Test
    void 기사_페이지는_og_태그를_먼저_읽고_내부_주소는_읽지_않는다() {
        ArticlePageClient.Page page = ArticlePageClient.parse("""
                <html><head><title>사이트 | 기사</title>
                <meta property="og:title" content="스타벅스 &#039;헬로키티&#039; 오픈런">
                <meta content="개점 전부터 줄이 늘어섰다." property="og:description"></head></html>""");
        assertThat(page.title()).isEqualTo("스타벅스 '헬로키티' 오픈런");
        assertThat(page.lead()).isEqualTo("개점 전부터 줄이 늘어섰다.");
        assertThat(ArticlePageClient.parse("<title> 제목만 </title>").title()).isEqualTo("제목만");

        assertThat(ArticlePageClient.fetchable("http://localhost:8080/admin")).isFalse();
        assertThat(ArticlePageClient.fetchable("http://192.168.0.1/")).isFalse();
        assertThat(ArticlePageClient.fetchable("ftp://news.example/a")).isFalse();
        assertThat(ArticlePageClient.fetchable(null)).isFalse();
    }

    @Test
    void 근거_재료_제목_요약에_이름이나_검색어가_하나도_없으면_수집하지_않는다() {
        List<TrendSignal> signals = List.of(
                new TrendSignal(TrendSignal.GOOGLE_TRENDS, "katseye", "코르티스, 팬덤 1주년 선물", null, "https://g/1"),
                new TrendSignal(TrendSignal.NAVER_NEWS, "유행", "요즘 인기템", "캣츠아이 굿즈가 품절", "https://n/2"));

        assertThat(TrendCandidateCollector.hasMatchingEvidence(draft("KATSEYE", List.of("캣츠아이"), List.of(0)), signals)).isFalse();
        assertThat(TrendCandidateCollector.hasMatchingEvidence(draft("KATSEYE", List.of("캣츠아이"), List.of(0, 1)), signals)).isTrue();
    }

    @Test
    void 자동_승인은_대표_기사가_있고_설명의_핵심이_확인됐을_때만이다() {
        assertThat(TrendAutoApprovePolicy.eligible(candidate(TrendDescriptionVerdict.SUPPORTED, "https://news/1"))).isTrue();
        // 핵심은 맞고 세부만 기사에 없는 PARTIAL 도 자동 승인한다 (#133)
        assertThat(TrendAutoApprovePolicy.eligible(candidate(TrendDescriptionVerdict.PARTIAL, "https://news/1"))).isTrue();
        // 유행 이유 자체가 기사와 다르면(UNSUPPORTED) 계속 막는다
        assertThat(TrendAutoApprovePolicy.eligible(candidate(TrendDescriptionVerdict.UNSUPPORTED, "https://news/1"))).isFalse();
        assertThat(TrendAutoApprovePolicy.eligible(candidate(null, null))).isFalse();
        assertThat(TrendAutoApprovePolicy.eligible(candidate(TrendDescriptionVerdict.SUPPORTED, null))).isFalse();
        assertThat(TrendAutoApprovePolicy.eligible(candidate(TrendDescriptionVerdict.PARTIAL, null))).isFalse();
    }

    @Test
    void PARTIAL_후보는_대표_기사가_확인된_것으로_보고_매일_다시_판단하지_않는다() {
        assertThat(candidate(TrendDescriptionVerdict.PARTIAL, "https://news/1").hasConfirmedArticle()).isTrue();
        assertThat(candidate(TrendDescriptionVerdict.UNSUPPORTED, "https://news/1").hasConfirmedArticle()).isFalse();
    }

    @Test
    void 관리자_승인에서_대표_기사를_못_찾으면_등록하지_않고_기사_없음으로_거절한다() {
        TrendCandidateService service = mock(TrendCandidateService.class);
        TrendCandidateArticleReviewer reviewer = mock(TrendCandidateArticleReviewer.class);
        TrendCandidateApprover approver = new TrendCandidateApprover(service, mock(GeminiTrendClient.class),
                mock(TrendItemRefresher.class), reviewer);
        when(reviewer.pickFor(eq(3), any())).thenReturn(TrendArticlePicker.Result.notFound("유행을 설명하는 기사가 없음"));

        TrendCandidateApproveResult result = approver.approve(3, null);

        assertThat(result.trendItemId()).isNull();
        assertThat(result.rejectReason()).isEqualTo(TrendRejectReason.NO_ARTICLE);
        InOrder order = inOrder(service);
        order.verify(service).saveArticleReview(eq(3), any());
        order.verify(service).rejectAutomatically(3, TrendRejectReason.NO_ARTICLE);
        verify(service, never()).register(anyInt(), any(), any(Boolean.class));
    }

    @Test
    void 링크를_직접_넣은_관리자_승인과_자동_승인은_대표_기사를_다시_고르지_않는다() {
        TrendCandidateService service = mock(TrendCandidateService.class);
        TrendCandidateArticleReviewer reviewer = mock(TrendCandidateArticleReviewer.class);
        TrendCandidateApprover approver = new TrendCandidateApprover(service, mock(GeminiTrendClient.class),
                mock(TrendItemRefresher.class), reviewer);
        when(service.register(anyInt(), any(), any(Boolean.class)))
                .thenReturn(new TrendCandidateService.ApprovedItem(7, "C0003", "치이카와", "ITEM", "설명", "예문"));

        approver.approve(3, new TrendCandidateApproveRequest(null, null, null, null, null, null, null, true, "https://news/manual"));
        approver.approve(4, TrendCandidateApproveRequest.asIs(), true);

        verify(reviewer, never()).pickFor(anyInt(), any());
    }

    @Test
    void 점검_결과는_기사_없음_설명_불일치면_내리고_통과한_지금_링크는_유지한다() {
        assertThat(TrendItemArticleChecker.decide(TrendArticlePicker.Result.notFound("없음"))).isEqualTo(Outcome.HIDDEN_NO_ARTICLE);
        assertThat(TrendItemArticleChecker.decide(found(TrendDescriptionVerdict.UNSUPPORTED, false))).isEqualTo(Outcome.HIDDEN_MISMATCH);
        assertThat(TrendItemArticleChecker.decide(found(TrendDescriptionVerdict.PARTIAL, true))).isEqualTo(Outcome.KEPT);
        assertThat(TrendItemArticleChecker.decide(found(TrendDescriptionVerdict.SUPPORTED, false))).isEqualTo(Outcome.REPLACED);
    }

    @Test
    void 일괄_점검은_내린_아이템_직접_지정_링크_최근_점검_아이템을_건너뛰고_판단을_못_하면_바꾸지_않는다() {
        TrendItemArticleWriter writer = mock(TrendItemArticleWriter.class);
        TrendArticlePicker picker = mock(TrendArticlePicker.class);
        TrendItemArticleChecker checker = new TrendItemArticleChecker(writer, picker, CLOCK);
        when(writer.snapshots()).thenReturn(List.of(
                item(1, false, false, null),
                item(2, true, false, null),
                item(3, false, true, null),
                item(4, false, false, NOW.minusDays(2)),
                item(5, false, false, NOW.minusDays(8))));
        // 판단 대상(1·5번)은 한 번에 묻는다
        when(picker.pickAll(anyList())).thenReturn(List.of(found(TrendDescriptionVerdict.SUPPORTED, true),
                TrendArticlePicker.Result.unavailable("Gemini 하루 한도 초과")));

        TrendItemCheckResult result = checker.checkAll(false);

        // 1번은 유지, 5번은 판단 못 함, 3·4번은 건너뜀, 2번(내림)은 목록에 없음
        assertThat(result.entries()).extracting(TrendItemCheckResult.Entry::trendItemId).containsExactlyInAnyOrder(1, 3, 4, 5);
        verify(picker).pickAll(argThat(list -> list.size() == 2));
        assertThat(result.kept()).isEqualTo(1);
        assertThat(result.unavailable()).isEqualTo(1);
        assertThat(result.skipped()).isEqualTo(2);
        verify(writer).apply(eq(1), eq(Outcome.KEPT), any(), any());
        verify(writer, never()).apply(eq(5), any(), any(), any());

        // force 면 최근 점검한 아이템도 다시 본다 (직접 지정 링크는 여전히 건너뜀)
        when(picker.pickAll(anyList())).thenReturn(List.of(found(TrendDescriptionVerdict.SUPPORTED, true),
                found(TrendDescriptionVerdict.SUPPORTED, true), found(TrendDescriptionVerdict.SUPPORTED, true)));
        assertThat(checker.checkAll(true).entries()).filteredOn(e -> e.trendItemId() == 4)
                .singleElement().satisfies(e -> assertThat(e.outcome()).isEqualTo("KEPT"));
    }

    @Test
    void 매일_대표_기사_판단은_오늘_잡힌_후보만_검색_관심도_높은_순으로_하루_16개까지_한_번에_묻는다() {
        TrendCandidateService service = mock(TrendCandidateService.class);
        TrendArticlePicker picker = mock(TrendArticlePicker.class);
        TrendCandidateArticleReviewer reviewer = new TrendCandidateArticleReviewer(service, picker, CLOCK);
        LocalDate today = LocalDate.now(CLOCK);
        List<TrendCandidateService.CandidateSnapshot> pending = new java.util.ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            pending.add(snapshot(i, today, false, null, BigDecimal.valueOf(i * 10)));
        }
        pending.add(snapshot(98, today.minusDays(1), false, null, BigDecimal.valueOf(999)));   // 오늘 안 잡힘
        pending.add(snapshot(99, today, true, null, BigDecimal.valueOf(999)));                 // 이미 확인됨
        pending.add(snapshot(97, today, false, NOW, BigDecimal.valueOf(999)));                // 오늘 이미 판단함
        when(service.pendingSnapshots()).thenReturn(pending);
        when(picker.pickAll(anyList())).thenAnswer(inv -> java.util.Collections.nCopies(
                ((List<?>) inv.getArgument(0)).size(), TrendArticlePicker.Result.notFound("없음")));

        reviewer.reviewPending(new java.util.ArrayList<>());

        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<List<TrendArticlePicker.Request>> captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(picker).pickAll(captor.capture());
        assertThat(captor.getValue()).hasSize(16);
        assertThat(captor.getValue().get(0).name()).isEqualTo("후보20");
        verify(service, never()).saveArticleReview(eq(98), any());
    }

    @Test
    void 매일_수집_전에_오래된_대기_후보를_정리하고_매주_검색_추이_전에_대표_기사를_점검한다() {
        TrendItemRefresher refresher = mock(TrendItemRefresher.class);
        TrendCandidateCollector collector = mock(TrendCandidateCollector.class);
        TrendCandidateService service = mock(TrendCandidateService.class);
        TrendItemArticleChecker checker = mock(TrendItemArticleChecker.class);
        TrendScheduler scheduler = new TrendScheduler(mock(TrendChartCollector.class), refresher, collector,
                mock(TrendCandidateRescorer.class), service, checker);

        scheduler.collectCandidates();
        scheduler.refreshTrendItems();

        InOrder daily = inOrder(service, collector);
        daily.verify(service).expireStale();
        daily.verify(collector).collect();
        InOrder weekly = inOrder(checker, refresher);
        weekly.verify(checker).checkAll(false);
        weekly.verify(refresher).refreshAll();
    }

    private static CandidateDraft draft(String name, List<String> keywords, List<Integer> evidence) {
        return new CandidateDraft(name, "PERSON", null, keywords, "설명", "예문", null, null, evidence, null);
    }

    private static TrendItemCandidate candidate(TrendDescriptionVerdict verdict, String url) {
        LocalDate day1 = LocalDate.of(2026, 11, 29);
        TrendItemCandidate c = TrendItemCandidate.builder().name("치이카와").category(TrendItemCategory.ITEM)
                .searchKeywords("치이카와").mentionCount(1).seenOn(day1).build();
        c.seenAgain(day1.plusDays(1), 1, "[]");
        c.updateSearchScore(150.0);
        c.applyAiReview(TrendAiRecommendation.APPROVE, TrendAiConfidence.HIGH, "이유");
        if (verdict != null || url != null) {
            c.applyArticleReview(url, new ArticleReview("제목", "이유", verdict, List.of(), NOW));
        }
        return c;
    }

    private static TrendArticlePicker.Result found(TrendDescriptionVerdict verdict, boolean keptCurrent) {
        return TrendArticlePicker.Result.found("https://news/1", "기사", "이유", verdict, List.of(), keptCurrent);
    }

    private static TrendCandidateService.CandidateSnapshot snapshot(int id, LocalDate lastSeen, boolean confirmed,
                                                                   LocalDateTime checkedAt, BigDecimal score) {
        return new TrendCandidateService.CandidateSnapshot(id, "후보" + id, "ITEM", List.of("후보" + id), "설명", null,
                List.of(), confirmed, checkedAt, lastSeen, score);
    }

    private static ItemSnapshot item(int id, boolean hidden, boolean manual, LocalDateTime checkedAt) {
        return new ItemSnapshot(id, "T000" + id, "아이템" + id, "FOOD", List.of("아이템" + id), "설명", "https://news/" + id,
                hidden, manual, checkedAt, List.of());
    }
}
