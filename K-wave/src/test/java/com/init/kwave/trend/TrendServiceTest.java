package com.init.kwave.trend;

import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.trend.controller.TrendController;
import com.init.kwave.trend.controller.TrendImportController;
import com.init.kwave.trend.dto.TrendChartItemResponse;
import com.init.kwave.trend.dto.TrendsResponse;
import com.init.kwave.trend.entity.TrendChartEntry;
import com.init.kwave.trend.entity.TrendSource;
import com.init.kwave.trend.repository.TrendChartEntryRepository;
import com.init.kwave.trend.service.TrendChartCollector;
import com.init.kwave.trend.service.TrendService;
import com.init.kwave.trend.service.TrendSongNameLoader;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrendServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 17);
    private static final LocalDate WEEK = LocalDate.of(2026, 11, 8);
    private static final LocalDateTime FETCHED = LocalDateTime.of(2026, 11, 17, 6, 0);

    private final TrendChartEntryRepository repository = mock(TrendChartEntryRepository.class);
    private final TrendSongNameLoader songNameLoader = new TrendSongNameLoader(
            mock(SongRepository.class), mock(ArtistRepository.class), mock(TranslatedTitleLoader.class));
    private final TrendService service = new TrendService(repository, mock(com.init.kwave.trend.service.TrendItemService.class), songNameLoader);

    @Test
    void 출처별_최근_기간을_보여_주고_Netflix_는_월요일부터_일요일까지다() {
        when(repository.findLatestPeriod(TrendSource.APPLE_MUSIC)).thenReturn(Optional.of(TODAY));
        when(repository.findLatestPeriod(TrendSource.NETFLIX_TV)).thenReturn(Optional.of(WEEK));
        when(repository.findBySourceAndPeriodDateOrderByRankNoAsc(TrendSource.APPLE_MUSIC, TODAY))
                .thenReturn(List.of(entry(TrendSource.APPLE_MUSIC, TODAY, "체포하겠어", null)));
        when(repository.findBySourceAndPeriodDateOrderByRankNoAsc(TrendSource.NETFLIX_TV, WEEK))
                .thenReturn(List.of(entry(TrendSource.NETFLIX_TV, WEEK, "막다른 직장", "Dead-End Job")));

        TrendsResponse trends = service.getTrends("en");

        assertThat(trends.songs().periodStart()).isEqualTo(TODAY);
        assertThat(trends.songs().periodEnd()).isEqualTo(TODAY);
        assertThat(trends.songs().fetchedAt()).isEqualTo(FETCHED);
        assertThat(trends.netflix().periodStart()).isEqualTo(LocalDate.of(2026, 11, 2));
        assertThat(trends.netflix().periodEnd()).isEqualTo(WEEK);
        // 영어 제목이 없으면 한국어 제목, 있으면 영어 제목
        assertThat(trends.songs().entries()).extracting(TrendChartItemResponse::title, TrendChartItemResponse::resolvedLanguage)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("체포하겠어", "ko"));
        assertThat(trends.netflix().entries()).extracting(TrendChartItemResponse::title, TrendChartItemResponse::resolvedLanguage)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Dead-End Job", "en"));
        assertThat(service.getTrends("ko").netflix().entries().get(0).title()).isEqualTo("막다른 직장");
    }

    @Test
    void 한국어_제목을_못_찾은_Netflix_작품은_ko_요청에도_영어_제목이고_언어는_en() {
        when(repository.findLatestPeriod(TrendSource.APPLE_MUSIC)).thenReturn(Optional.empty());
        when(repository.findLatestPeriod(TrendSource.NETFLIX_TV)).thenReturn(Optional.of(WEEK));
        when(repository.findBySourceAndPeriodDateOrderByRankNoAsc(TrendSource.NETFLIX_TV, WEEK))
                .thenReturn(List.of(entry(TrendSource.NETFLIX_TV, WEEK, "Dead-End Job", "Dead-End Job")));

        TrendChartItemResponse ko = service.getTrends("ko").netflix().entries().get(0);
        TrendChartItemResponse ja = service.getTrends("ja").netflix().entries().get(0);

        assertThat(ko.title()).isEqualTo("Dead-End Job");
        assertThat(ko.resolvedLanguage()).isEqualTo("en");
        assertThat(ja.resolvedLanguage()).isEqualTo("en");
    }

    @Test
    void 아직_받은_적_없는_출처는_빈_섹션이다() {
        when(repository.findLatestPeriod(TrendSource.APPLE_MUSIC)).thenReturn(Optional.empty());
        when(repository.findLatestPeriod(TrendSource.NETFLIX_TV)).thenReturn(Optional.empty());

        TrendsResponse trends = service.getTrends("en");

        assertThat(trends.songs().entries()).isEmpty();
        assertThat(trends.songs().periodEnd()).isNull();
        assertThat(trends.netflix().entries()).isEmpty();
    }

    @Test
    void 조회_lang_기본값은_en_이고_소문자로_넘긴다() {
        TrendService trendService = mock(TrendService.class);
        TrendController controller = new TrendController(trendService, mock(com.init.kwave.trend.service.TrendItemService.class));

        controller.getTrends(null);
        controller.getTrends("JA");

        verify(trendService).getTrends("en");
        verify(trendService).getTrends("ja");
    }

    @Test
    void 수동_갱신은_source_로_고를_수_있고_Netflix_는_다시_받으며_잘못된_source_는_거절한다() {
        TrendChartCollector collector = mock(TrendChartCollector.class);
        TrendImportController controller = new TrendImportController(collector, mock(com.init.kwave.trend.service.TrendItemCsvImportService.class), mock(com.init.kwave.trend.service.TrendItemRefresher.class));

        controller.refresh("netflix_tv");
        verify(collector).collectNetflix(true);
        verify(collector, never()).collectAppleMusic();

        controller.refresh(null);
        verify(collector).collectAppleMusic();

        assertThatThrownBy(() -> controller.refresh("spotify"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("source");
    }

    private static TrendChartEntry entry(TrendSource source, LocalDate period, String title, String titleEn) {
        return TrendChartEntry.builder().source(source).periodDate(period).rankNo(1)
                .title(title).titleEn(titleEn).fetchedAt(FETCHED).build();
    }
}
