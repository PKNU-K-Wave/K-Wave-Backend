package com.init.kwave.trend.service;

import com.init.kwave.trend.client.GeminiTrendClient;
import com.init.kwave.trend.client.GeminiTrendClient.CandidateDraft;
import com.init.kwave.trend.client.GeminiTrendClient.TranslationDraft;
import com.init.kwave.trend.client.GoogleTrendsRssClient;
import com.init.kwave.trend.client.NaverNewsClient;
import com.init.kwave.trend.client.TrendSignal;
import com.init.kwave.trend.client.WikimediaImageClient;
import com.init.kwave.trend.dto.TrendCandidateApproveRequest;
import com.init.kwave.trend.dto.TrendCandidateApproveResult;
import com.init.kwave.trend.dto.TrendCandidateCollectResult;
import com.init.kwave.trend.dto.TrendCandidateEvidence;
import com.init.kwave.trend.entity.TrendBadge;
import com.init.kwave.trend.entity.TrendItemStatus;
import com.init.kwave.trend.service.TrendCandidateService.ApprovedItem;
import com.init.kwave.trend.service.TrendCandidateWriter.Outcome;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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

class TrendCandidateOrchestrationTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-18T00:00:00Z"), ZoneId.of("Asia/Seoul"));

    private final GoogleTrendsRssClient google = mock(GoogleTrendsRssClient.class);
    private final NaverNewsClient naver = mock(NaverNewsClient.class);
    private final GeminiTrendClient gemini = mock(GeminiTrendClient.class);
    private final WikimediaImageClient wikimedia = mock(WikimediaImageClient.class);
    private final TrendCandidateWriter writer = mock(TrendCandidateWriter.class);
    private final TrendCandidateCollector collector = new TrendCandidateCollector(google, naver, gemini, wikimedia, writer, CLOCK);

    @Test
    void Gemini_키가_없으면_아무것도_모으지_않는다() {
        when(gemini.isEnabled()).thenReturn(false);

        TrendCandidateCollectResult result = collector.collect();

        assertThat(result.enabled()).isFalse();
        verifyNoInteractions(google, naver, writer);
    }

    @Test
    void 구글이_실패해도_뉴스로_계속하고_같은_링크는_한_번만_넘긴다() {
        when(gemini.isEnabled()).thenReturn(true);
        when(naver.isEnabled()).thenReturn(true);
        when(google.fetchKorea()).thenThrow(new IllegalStateException("timeout"));
        TrendSignal news = new TrendSignal(TrendSignal.NAVER_NEWS, "오픈런", "치이카와 굿즈 오픈런", null, "https://n/1");
        when(naver.latest(anyString(), anyInt())).thenReturn(List.of(news));
        when(writer.knownNames()).thenReturn(new TrendCandidateWriter.KnownNames(List.of("두쫀쿠"), List.of("치이카와")));
        when(gemini.classify(anyList(), anyList(), anyList())).thenReturn(List.of());

        TrendCandidateCollectResult result = collector.collect();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TrendSignal>> signals = ArgumentCaptor.forClass(List.class);
        verify(gemini).classify(signals.capture(), eq(List.of("두쫀쿠")), eq(List.of("치이카와")));
        assertThat(signals.getValue()).containsExactly(news);
        assertThat(result.signals()).isEqualTo(1);
        assertThat(result.errors()).anyMatch(e -> e.startsWith("google"));
    }

    @Test
    void 이미지는_새_음식_아이템만_찾고_결과를_종류별로_센다() {
        when(gemini.isEnabled()).thenReturn(true);
        when(naver.isEnabled()).thenReturn(false);
        when(google.fetchKorea()).thenReturn(List.of(
                new TrendSignal(TrendSignal.GOOGLE_TRENDS, "생초코모찌", "편의점 품절", null, "https://g/1"),
                new TrendSignal(TrendSignal.GOOGLE_TRENDS, "스카프리오", "남대문 오픈런", null, "https://g/2")));
        CandidateDraft food = draft("생초코모찌", "FOOD", 0);
        CandidateDraft place = draft("스카프리오", "PLACE", 1);
        when(writer.knownNames()).thenReturn(new TrendCandidateWriter.KnownNames(List.of(), List.of()));
        when(gemini.classify(anyList(), anyList(), anyList())).thenReturn(List.of(food, place));
        when(writer.isNew(anyString())).thenReturn(true);
        when(wikimedia.findFirstFree("query")).thenReturn(Optional.empty());
        when(writer.save(eq(food), anyList(), any(), any())).thenReturn(Outcome.CREATED);
        when(writer.save(eq(place), anyList(), any(), any())).thenReturn(Outcome.UPDATED);

        TrendCandidateCollectResult result = collector.collect();

        verify(wikimedia).findFirstFree("query");
        verify(writer).save(eq(food), eq(List.of(new TrendCandidateEvidence(TrendSignal.GOOGLE_TRENDS, "편의점 품절", "https://g/1"))),
                eq(Optional.empty()), eq(LocalDate.of(2026, 11, 18)));
        assertThat(result.created()).isEqualTo(1);
        assertThat(result.updated()).isEqualTo(1);
        assertThat(result.errors()).contains("네이버 키 없음, 뉴스 건너뜀");
    }

    @Test
    void 승인은_번역이_실패해도_아이템을_등록하고_경고만_남긴다() {
        TrendCandidateService service = mock(TrendCandidateService.class);
        TrendItemRefresher refresher = mock(TrendItemRefresher.class);
        TrendCandidateApprover approver = new TrendCandidateApprover(service, gemini, refresher);
        when(service.register(eq(3), any())).thenReturn(new ApprovedItem(7, "C0003", "치이카와", "ITEM", "설명", "예문"));
        when(gemini.isEnabled()).thenReturn(true);
        when(gemini.translate(anyString(), anyString(), anyString(), anyString())).thenThrow(new IllegalStateException("429"));
        when(refresher.refreshOne(7)).thenReturn(Optional.empty());

        TrendCandidateApproveResult result = approver.approve(3, null);

        assertThat(result.trendItemId()).isEqualTo(7);
        assertThat(result.translatedLanguages()).isEmpty();
        assertThat(result.badge()).isNull();
        assertThat(result.warnings()).hasSize(2).anyMatch(w -> w.contains("번역 실패")).anyMatch(w -> w.contains("검색 추이"));
        verify(service, never()).saveMachineTranslations(any(), any());
    }

    @Test
    void 승인하면_번역을_저장하고_배지를_돌려준다() {
        TrendCandidateService service = mock(TrendCandidateService.class);
        TrendItemRefresher refresher = mock(TrendItemRefresher.class);
        TrendCandidateApprover approver = new TrendCandidateApprover(service, gemini, refresher);
        when(service.register(eq(3), any(TrendCandidateApproveRequest.class)))
                .thenReturn(new ApprovedItem(7, "C0003", "치이카와", "ITEM", "설명", "예문"));
        when(gemini.isEnabled()).thenReturn(true);
        Map<String, TranslationDraft> translations = Map.of("en", new TranslationDraft("Chiikawa", "d", "m"),
                "ja", new TranslationDraft("ちいかわ", "d", "m"), "zh", new TranslationDraft("吉伊卡哇", "d", "m"));
        when(gemini.translate("치이카와", "ITEM", "설명", "예문")).thenReturn(translations);
        when(refresher.refreshOne(7)).thenReturn(Optional.of(new TrendBadgeCalculator.Result(TrendBadge.STEADY, TrendItemStatus.ACTIVE)));

        TrendCandidateApproveResult result = approver.approve(3, TrendCandidateApproveRequest.asIs());

        verify(service).saveMachineTranslations(7, translations);
        assertThat(result.translatedLanguages()).containsExactlyInAnyOrder("en", "ja", "zh");
        assertThat(result.badge()).isEqualTo(TrendBadge.STEADY);
        assertThat(result.warnings()).isEmpty();
    }

    private static CandidateDraft draft(String name, String category, int evidenceId) {
        return new CandidateDraft(name, category, null, List.of(name), "설명", "예문", null, "query", List.of(evidenceId));
    }
}
