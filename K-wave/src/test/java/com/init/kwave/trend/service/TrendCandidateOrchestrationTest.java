package com.init.kwave.trend.service;

import com.init.kwave.trend.client.GeminiTrendClient;
import com.init.kwave.trend.client.GeminiTrendClient.CandidateDraft;
import com.init.kwave.trend.client.GeminiTrendClient.TranslationDraft;
import com.init.kwave.trend.client.GoogleTrendsRssClient;
import com.init.kwave.trend.client.NaverNewsClient;
import com.init.kwave.trend.client.TrendSignal;
import com.init.kwave.trend.client.WikimediaImageClient;
import com.init.kwave.trend.dto.TrendCandidateApproveRequest;
import com.init.kwave.trend.entity.TrendDescriptionVerdict;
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
import static org.mockito.ArgumentMatchers.isNull;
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
    private final TrendSearchScorer scorer = mock(TrendSearchScorer.class);
    private final TrendCandidateAutoApprover autoApprover = mock(TrendCandidateAutoApprover.class);
    private final TrendCandidateArticleReviewer articleReviewer = mock(TrendCandidateArticleReviewer.class);
    private final TrendCandidateCollector collector = new TrendCandidateCollector(google, naver, gemini, wikimedia, writer, scorer,
            autoApprover, articleReviewer, CLOCK);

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
        when(writer.knownNames()).thenReturn(new TrendCandidateWriter.KnownNames(List.of("두쫀쿠"), List.of("치이카와"), List.of()));
        when(gemini.classify(anyList(), anyList(), anyList(), anyList())).thenReturn(List.of());

        TrendCandidateCollectResult result = collector.collect();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TrendSignal>> signals = ArgumentCaptor.forClass(List.class);
        verify(gemini).classify(signals.capture(), eq(List.of("두쫀쿠")), eq(List.of("치이카와")), eq(List.of()));
        assertThat(signals.getValue()).containsExactly(news);
        assertThat(result.signals()).isEqualTo(1);
        assertThat(result.errors()).anyMatch(e -> e.startsWith("google"));
    }

    @Test
    void 이미지는_새_음식_아이템만_찾고_결과를_종류별로_센다() {
        when(gemini.isEnabled()).thenReturn(true);
        when(naver.isEnabled()).thenReturn(false);
        when(google.fetchKorea()).thenReturn(List.of(
                new TrendSignal(TrendSignal.GOOGLE_TRENDS, "생초코모찌", "편의점 품절", "생초코모찌 품절", "https://g/1"),
                new TrendSignal(TrendSignal.GOOGLE_TRENDS, "스카프리오", "남대문 오픈런", "스카프리오 오픈런", "https://g/2")));
        CandidateDraft food = draft("생초코모찌", "FOOD", 0);
        CandidateDraft place = draft("스카프리오", "PLACE", 1);
        when(writer.knownNames()).thenReturn(new TrendCandidateWriter.KnownNames(List.of(), List.of(), List.of()));
        when(gemini.classify(anyList(), anyList(), anyList(), anyList())).thenReturn(List.of(food, place));
        when(writer.known(anyString())).thenReturn(TrendCandidateWriter.Known.NEW);
        when(scorer.score(anyString(), anyList())).thenReturn(Optional.empty());
        when(wikimedia.findFirstFree("query")).thenReturn(Optional.empty());
        when(writer.save(eq(food), anyList(), any(), any(), any())).thenReturn(Outcome.CREATED);
        when(writer.save(eq(place), anyList(), any(), any(), any())).thenReturn(Outcome.UPDATED);

        TrendCandidateCollectResult result = collector.collect();

        verify(wikimedia).findFirstFree("query");
        verify(writer).save(eq(food), eq(List.of(new TrendCandidateEvidence(TrendSignal.GOOGLE_TRENDS, "편의점 품절", "https://g/1"))),
                eq(Optional.empty()), isNull(), eq(LocalDate.of(2026, 11, 18)));
        assertThat(result.created()).isEqualTo(1);
        assertThat(result.updated()).isEqualTo(1);
        assertThat(result.errors()).contains("네이버 키 없음, 뉴스 건너뜀");
    }

    @Test
    void 새_후보는_검색량_미달이면_버리고_점수를_못_구하면_저장하고_이미_있던_후보는_점수만_갱신한다() {
        when(gemini.isEnabled()).thenReturn(true);
        when(naver.isEnabled()).thenReturn(false);
        when(google.fetchKorea()).thenReturn(List.of(
                new TrendSignal(TrendSignal.GOOGLE_TRENDS, "a", "기사 a", "K-뜨개 유행", "https://g/a"),
                new TrendSignal(TrendSignal.GOOGLE_TRENDS, "b", "기사 b", "데이터랩 장애 화제", "https://g/b"),
                new TrendSignal(TrendSignal.GOOGLE_TRENDS, "c", "기사 c", "주지훈 짤 확산", "https://g/c"),
                new TrendSignal(TrendSignal.GOOGLE_TRENDS, "d", "기사 d", "두쫀쿠 오픈런", "https://g/d")));
        CandidateDraft low = draft("K-뜨개", "MEME", 0);
        CandidateDraft unknown = draft("데이터랩 장애", "ITEM", 1);
        CandidateDraft existingLow = draft("주지훈 짤", "MEME", 2);
        CandidateDraft item = draft("두쫀쿠", "FOOD", 3);
        when(writer.knownNames()).thenReturn(new TrendCandidateWriter.KnownNames(List.of(), List.of(), List.of()));
        when(gemini.classify(anyList(), anyList(), anyList(), anyList())).thenReturn(List.of(low, unknown, existingLow, item));
        when(writer.known("K-뜨개")).thenReturn(TrendCandidateWriter.Known.NEW);
        when(writer.known("데이터랩 장애")).thenReturn(TrendCandidateWriter.Known.NEW);
        when(writer.known("주지훈 짤")).thenReturn(TrendCandidateWriter.Known.CANDIDATE);
        when(writer.known("두쫀쿠")).thenReturn(TrendCandidateWriter.Known.ITEM);
        when(scorer.score(eq("K-뜨개"), anyList())).thenReturn(Optional.of(0.0));
        when(scorer.score(eq("데이터랩 장애"), anyList())).thenReturn(Optional.empty());
        when(scorer.score(eq("주지훈 짤"), anyList())).thenReturn(Optional.of(47.6));
        when(writer.save(any(), anyList(), any(), any(), any())).thenReturn(Outcome.CREATED);
        when(writer.save(eq(existingLow), anyList(), any(), any(), any())).thenReturn(Outcome.UPDATED);

        TrendCandidateCollectResult result = collector.collect();

        assertThat(result.skippedLowSearch()).isEqualTo(1);
        assertThat(result.skippedExisting()).isEqualTo(1);
        assertThat(result.created()).isEqualTo(1);
        assertThat(result.updated()).isEqualTo(1);
        verify(writer, never()).save(eq(low), anyList(), any(), any(), any());
        verify(writer).save(eq(unknown), anyList(), any(), isNull(), any());
        verify(writer).save(eq(existingLow), anyList(), eq(Optional.empty()), eq(47.6), any());
        // 이미 아이템인 이름은 점수도 구하지 않는다
        verify(scorer, never()).score(eq("두쫀쿠"), anyList());
    }

    @Test
    void 승인은_번역이_실패해도_아이템을_등록하고_경고만_남긴다() {
        TrendCandidateService service = mock(TrendCandidateService.class);
        TrendItemRefresher refresher = mock(TrendItemRefresher.class);
        TrendCandidateApprover approver = new TrendCandidateApprover(service, gemini, refresher, articleReviewer);
        when(articleReviewer.pickFor(eq(3), any())).thenReturn(TrendArticlePicker.Result.found(
                "https://news/1", "치이카와 굿즈 오픈런", "주제 기사", TrendDescriptionVerdict.SUPPORTED, List.of(), false));
        when(service.register(eq(3), any(), eq(false))).thenReturn(new ApprovedItem(7, "C0003", "치이카와", "ITEM", "설명", "예문"));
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
        TrendCandidateApprover approver = new TrendCandidateApprover(service, gemini, refresher, articleReviewer);
        when(articleReviewer.pickFor(eq(3), any())).thenReturn(TrendArticlePicker.Result.found(
                "https://news/1", "치이카와 굿즈 오픈런", "주제 기사", TrendDescriptionVerdict.SUPPORTED, List.of(), false));
        when(service.register(eq(3), any(TrendCandidateApproveRequest.class), eq(false)))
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
        return new CandidateDraft(name, category, null, List.of(name), "설명", "예문", null, "query", List.of(evidenceId), null);
    }
}
