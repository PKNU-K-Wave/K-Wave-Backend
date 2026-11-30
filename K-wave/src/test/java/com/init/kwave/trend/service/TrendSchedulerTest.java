package com.init.kwave.trend.service;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrendSchedulerTest {

    private final TrendChartCollector chartCollector = mock(TrendChartCollector.class);
    private final TrendItemRefresher itemRefresher = mock(TrendItemRefresher.class);
    private final TrendCandidateCollector candidateCollector = mock(TrendCandidateCollector.class);
    private final TrendCandidateRescorer candidateRescorer = mock(TrendCandidateRescorer.class);
    private final TrendCandidateService candidateService = mock(TrendCandidateService.class);
    private final TrendItemArticleChecker articleChecker = mock(TrendItemArticleChecker.class);
    private final TrendScheduler scheduler =
            new TrendScheduler(chartCollector, itemRefresher, candidateCollector, candidateRescorer, candidateService, articleChecker);

    @Test
    void 매일_후보_수집_전에_점수_없는_대기_후보를_먼저_정리한다() {
        scheduler.collectCandidates();

        InOrder order = inOrder(candidateRescorer, candidateCollector);
        order.verify(candidateRescorer).rescorePending();
        order.verify(candidateCollector).collect();
    }

    @Test
    void 정리가_실패해도_수집은_한다() {
        when(candidateRescorer.rescorePending()).thenThrow(new IllegalStateException("datalab down"));

        scheduler.collectCandidates();

        verify(candidateCollector).collect();
    }
}
