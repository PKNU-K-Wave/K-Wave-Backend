package com.init.kwave.trend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.trend.client.GeminiTrendClient;
import com.init.kwave.trend.client.GeminiTrendClient.AiReview;
import com.init.kwave.trend.client.GeminiTrendClient.CandidateDraft;
import com.init.kwave.trend.client.GoogleTrendsRssClient;
import com.init.kwave.trend.client.NaverDataLabClient;
import com.init.kwave.trend.client.NaverNewsClient;
import com.init.kwave.trend.client.TrendSignal;
import com.init.kwave.trend.client.WikimediaImageClient;
import com.init.kwave.trend.dto.TrendCandidateApproveRequest;
import com.init.kwave.trend.entity.ArticleReview;
import com.init.kwave.trend.entity.TrendAiConfidence;
import com.init.kwave.trend.entity.TrendDescriptionVerdict;
import com.init.kwave.trend.entity.TrendAiRecommendation;
import com.init.kwave.trend.entity.TrendBadge;
import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemCandidate;
import com.init.kwave.trend.entity.TrendItemCategory;
import com.init.kwave.trend.entity.TrendItemStatus;
import com.init.kwave.trend.repository.TrendItemRepository;
import com.init.kwave.trend.service.TrendCandidateService.AutoApprovable;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// #104: 자동 승인 조건, 켜고 끄기, Gemini 추천 읽기, 내린 아이템의 검색 추이 갱신
class TrendAutoApproveTest {

    private static final LocalDate DAY1 = LocalDate.of(2026, 11, 28);
    private static final LocalDate DAY2 = LocalDate.of(2026, 11, 29);

    @Test
    void 확신_높음_검색_관심도_100점_이상_이틀_이상_언급을_모두_만족해야_자동_승인한다() {
        assertThat(TrendAutoApprovePolicy.eligible(candidate(TrendAiRecommendation.APPROVE, TrendAiConfidence.HIGH, 100.0, DAY2)))
                .isTrue();
        // 하나라도 모자라면 대기 목록에 남긴다
        assertThat(TrendAutoApprovePolicy.eligible(candidate(TrendAiRecommendation.APPROVE, TrendAiConfidence.MEDIUM, 300.0, DAY2)))
                .isFalse();
        assertThat(TrendAutoApprovePolicy.eligible(candidate(TrendAiRecommendation.APPROVE, TrendAiConfidence.HIGH, 99.9, DAY2)))
                .isFalse();
        assertThat(TrendAutoApprovePolicy.eligible(candidate(TrendAiRecommendation.APPROVE, TrendAiConfidence.HIGH, 300.0, DAY1)))
                .isFalse();
        assertThat(TrendAutoApprovePolicy.eligible(candidate(TrendAiRecommendation.HOLD, TrendAiConfidence.HIGH, 300.0, DAY2)))
                .isFalse();
        assertThat(TrendAutoApprovePolicy.eligible(candidate(TrendAiRecommendation.APPROVE, TrendAiConfidence.HIGH, null, DAY2)))
                .isFalse();
        assertThat(TrendAutoApprovePolicy.eligible(candidate(null, null, 300.0, DAY2))).isFalse();
    }

    @Test
    void 추천을_못_받으면_예전_추천을_지워_자동_승인하지_않는다() {
        TrendItemCandidate c = candidate(TrendAiRecommendation.APPROVE, TrendAiConfidence.HIGH, 300.0, DAY2);

        c.applyAiReview(TrendAiRecommendation.APPROVE, null, "확신 없음");

        assertThat(c.getAiRecommendation()).isNull();
        assertThat(c.getAiReason()).isNull();
        assertThat(TrendAutoApprovePolicy.eligible(c)).isFalse();
    }

    @Test
    void 끄면_추천만_저장하고_아무것도_승인하지_않는다() {
        TrendCandidateService service = mock(TrendCandidateService.class);
        TrendCandidateApprover approver = mock(TrendCandidateApprover.class);

        List<String> approved = new TrendCandidateAutoApprover(service, approver, false).run(new ArrayList<>());

        assertThat(approved).isEmpty();
        verifyNoInteractions(service, approver);
    }

    @Test
    void 켜면_조건을_만족한_후보를_자동_승인으로_기록하고_하나가_실패해도_계속한다() {
        TrendCandidateService service = mock(TrendCandidateService.class);
        TrendCandidateApprover approver = mock(TrendCandidateApprover.class);
        when(service.autoApprovable()).thenReturn(List.of(new AutoApprovable(1, "치이카와"), new AutoApprovable(2, "두쫀쿠")));
        when(approver.approve(eq(2), any(), eq(true))).thenThrow(new IllegalArgumentException("같은 이름의 유행 아이템이 이미 있습니다"));
        List<String> errors = new ArrayList<>();

        List<String> approved = new TrendCandidateAutoApprover(service, approver, true).run(errors);

        assertThat(approved).containsExactly("치이카와");
        assertThat(errors).singleElement().asString().contains("두쫀쿠");
        verify(approver).approve(eq(1), eq(TrendCandidateApproveRequest.asIs()), eq(true));
        verify(approver, never()).approve(anyInt(), any(), eq(false));
    }

    @Test
    void 수집이_끝나면_자동_승인을_돌리고_결과에_이름을_남긴다() {
        GeminiTrendClient gemini = mock(GeminiTrendClient.class);
        TrendCandidateWriter writer = mock(TrendCandidateWriter.class);
        TrendCandidateAutoApprover autoApprover = mock(TrendCandidateAutoApprover.class);
        GoogleTrendsRssClient google = mock(GoogleTrendsRssClient.class);
        NaverNewsClient naver = mock(NaverNewsClient.class);
        when(gemini.isEnabled()).thenReturn(true);
        when(google.fetchKorea()).thenReturn(List.of(
                new TrendSignal(TrendSignal.GOOGLE_TRENDS, "치이카와", "굿즈 오픈런", null, "https://g/1")));
        when(writer.knownNames()).thenReturn(new TrendCandidateWriter.KnownNames(List.of(), List.of(), List.of()));
        when(gemini.classify(anyList(), anyList(), anyList(), anyList())).thenReturn(List.of());
        when(autoApprover.run(anyList())).thenReturn(List.of("치이카와"));
        TrendCandidateCollector collector = new TrendCandidateCollector(google, naver, gemini,
                mock(WikimediaImageClient.class), writer, mock(TrendSearchScorer.class), autoApprover,
                mock(TrendCandidateArticleReviewer.class), Clock.fixed(Instant.parse("2026-11-29T00:00:00Z"), ZoneId.of("Asia/Seoul")));

        assertThat(collector.collect().autoApproved()).containsExactly("치이카와");
    }

    @Test
    void Gemini_추천이_없거나_정해진_값이_아니면_추천_없음으로_읽는다() throws Exception {
        JsonNode array = new ObjectMapper().readTree("""
                [
                  {"name": "치이카와", "category": "ITEM", "search_keywords": ["치이카와"], "evidence_ids": [0],
                   "recommendation": "approve", "confidence": "HIGH", "reason": "승인한 캐릭터 굿즈와 비슷함"},
                  {"name": "두쫀쿠", "category": "FOOD", "search_keywords": ["두쫀쿠"], "evidence_ids": [0],
                   "recommendation": "MAYBE", "confidence": "HIGH"},
                  {"name": "말랑이", "category": "ITEM", "search_keywords": ["말랑이"], "evidence_ids": [0]}
                ]""");

        List<CandidateDraft> drafts = GeminiTrendClient.parseDrafts(array, 1);

        assertThat(drafts).hasSize(3);
        assertThat(drafts.get(0).review()).isEqualTo(
                new AiReview(TrendAiRecommendation.APPROVE, TrendAiConfidence.HIGH, "승인한 캐릭터 굿즈와 비슷함"));
        assertThat(drafts.get(1).review()).isEqualTo(AiReview.NONE);
        assertThat(drafts.get(2).review()).isEqualTo(AiReview.NONE);
    }

    @Test
    void 내린_아이템은_검색_추이를_다시_구하지_않고_다시_계산돼도_숨김을_유지한다() {
        NaverDataLabClient dataLab = mock(NaverDataLabClient.class);
        TrendItemRepository repository = mock(TrendItemRepository.class);
        TrendItem hidden = TrendItem.builder().externalItemId("C0001").name("치이카와").category(TrendItemCategory.ITEM)
                .searchKeywords("치이카와").startedOn(DAY1).build();
        hidden.hide();
        when(dataLab.isEnabled()).thenReturn(true);
        when(repository.findAll()).thenReturn(List.of(hidden));

        var result = new TrendItemRefresher(dataLab, repository, mock(TrendItemTrendWriter.class),
                Clock.fixed(Instant.parse("2026-11-29T00:00:00Z"), ZoneId.of("Asia/Seoul"))).refreshAll();

        assertThat(result.updated()).isZero();
        verify(dataLab, never()).weeklyTrend(anyString(), anyList(), any(), any());
        hidden.applyTrend(TrendBadge.RISING, TrendItemStatus.ACTIVE, DAY2);
        assertThat(hidden.getStatus()).isEqualTo(TrendItemStatus.HIDDEN);
    }

    private static TrendItemCandidate candidate(TrendAiRecommendation recommendation, TrendAiConfidence confidence, Double score,
                                                LocalDate lastSeen) {
        TrendItemCandidate c = TrendItemCandidate.builder().name("치이카와").category(TrendItemCategory.ITEM)
                .searchKeywords("치이카와").mentionCount(1).seenOn(DAY1).build();
        if (lastSeen.isAfter(DAY1)) {
            c.seenAgain(lastSeen, 1, "[]");
        }
        c.updateSearchScore(score);
        c.applyAiReview(recommendation, confidence, "이유");
        // 조건 4 (#131): 대표 기사가 있고 설명이 확인됨
        c.applyArticleReview("https://news/1", new ArticleReview("치이카와 굿즈 오픈런", "주제 기사",
                TrendDescriptionVerdict.SUPPORTED, List.of(), DAY2.atStartOfDay()));
        return c;
    }
}
