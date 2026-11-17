package com.init.kwave.trend;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.Category;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.trend.client.AppleMusicChartClient;
import com.init.kwave.trend.client.AppleMusicChartClient.ChartSong;
import com.init.kwave.trend.client.NetflixTop10Client;
import com.init.kwave.trend.client.NetflixTop10Client.WeeklyShow;
import com.init.kwave.trend.client.TmdbTvClient;
import com.init.kwave.trend.client.TmdbTvClient.TvInfo;
import com.init.kwave.trend.dto.TrendRefreshResult;
import com.init.kwave.trend.entity.TrendChartEntry;
import com.init.kwave.trend.entity.TrendSource;
import com.init.kwave.trend.repository.TrendChartEntryRepository;
import com.init.kwave.trend.service.TrendChartCollector;
import com.init.kwave.trend.service.TrendChartWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 수집 → 연결 → 저장을 H2 에서 실제 쿼리로 확인한다 (외부 클라이언트만 가짜)
@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:trend;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TrendChartCollectorTest {

    // 한국 시간 2026-11-17 06:30
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-16T21:30:00Z"), ZoneId.of("Asia/Seoul"));
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 17);
    private static final LocalDate WEEK = LocalDate.of(2026, 11, 8);

    @Autowired TestEntityManager em;
    @Autowired SongRepository songRepository;
    @Autowired ArtistRepository artistRepository;
    @Autowired ContentRepository contentRepository;
    @Autowired TrendChartEntryRepository entryRepository;

    private final AppleMusicChartClient apple = mock(AppleMusicChartClient.class);
    private final NetflixTop10Client netflix = mock(NetflixTop10Client.class);
    private final TmdbTvClient tmdb = mock(TmdbTvClient.class);
    private TrendChartCollector collector;
    private Category category;

    private Artist illit;
    private Song illitSong;
    private Content drama;

    @BeforeEach
    void setUp() {
        collector = new TrendChartCollector(apple, netflix, tmdb, songRepository, artistRepository,
                contentRepository, entryRepository, new TrendChartWriter(entryRepository), CLOCK);
        illit = em.persist(Artist.builder().content(content("IDOL", null)).name("ILLIT")
                .externalArtistId("A0065").isGroup(true).itunesId("1734551937").build());
        illitSong = em.persist(Song.builder().content(content("SONG", null)).artist(illit).title("Magnetic")
                .externalMusicId("M1").itunesTrackId("999").build());
        drama = content("DRAMA", 500L);
        content("MOVIE", 600L);
        em.flush();
        when(tmdb.findByEnglishTitle(anyString())).thenReturn(Optional.empty());
    }

    @Test
    void Apple_은_iTunes_ID_가_같을_때만_곡과_아티스트를_연결한다() {
        when(apple.fetchKoreaTopSongs(anyInt())).thenReturn(List.of(
                song(1, "6818511627", "체포하겠어", "1734551937", "아일릿"),
                song(2, "999", "Magnetic", "1734551937", "아일릿"),
                song(3, "222", "With", "333", "리센느")));

        TrendRefreshResult result = collector.collectAppleMusic();

        assertThat(result).isEqualTo(new TrendRefreshResult(TrendSource.APPLE_MUSIC, TODAY, 3, 2, false));
        List<TrendChartEntry> saved = entries(TrendSource.APPLE_MUSIC, TODAY);
        assertThat(saved).extracting(TrendChartEntry::getSongId).containsExactly(null, illitSong.getSongId(), null);
        assertThat(saved).extracting(TrendChartEntry::getArtistId).containsExactly(illit.getArtistId(), illit.getArtistId(), null);
        assertThat(saved.get(0).getSubtitle()).isEqualTo("아일릿");
        assertThat(saved.get(0).getFetchedAt()).isEqualTo("2026-11-17T06:30:00");
    }

    @Test
    void Apple_은_같은_날_다시_받으면_덮어쓰고_빈_응답이면_직전_저장본을_둔다() {
        when(apple.fetchKoreaTopSongs(anyInt()))
                .thenReturn(List.of(song(1, "1", "A", null, "x"), song(2, "2", "B", null, "y")))
                .thenReturn(List.of(song(1, "3", "C", null, "z")))
                .thenReturn(List.of());

        collector.collectAppleMusic();
        collector.collectAppleMusic();
        TrendRefreshResult empty = collector.collectAppleMusic();

        assertThat(entries(TrendSource.APPLE_MUSIC, TODAY)).extracting(TrendChartEntry::getTitle).containsExactly("C");
        assertThat(empty.skipped()).isTrue();
    }

    @Test
    void Netflix_는_TMDB_정보로_한국어_제목을_붙이고_같은_ID_의_드라마만_연결한다() {
        when(netflix.fetchLatestKoreaTv()).thenReturn(List.of(
                new WeeklyShow(WEEK, 1, "Dead-End Job", "Limited Series", 2),
                new WeeklyShow(WEEK, 2, "Movie Id Clash", null, 1),
                new WeeklyShow(WEEK, 3, "Unknown Show", "Season 2", 5)));
        when(tmdb.findByEnglishTitle("Dead-End Job"))
                .thenReturn(Optional.of(new TvInfo(500, "막다른 직장", "Dead-End Job", "日本語", "简体", "poster", true)));
        when(tmdb.findByEnglishTitle("Movie Id Clash"))
                .thenReturn(Optional.of(new TvInfo(600, null, "Movie Id Clash", null, null, null, false)));

        TrendRefreshResult result = collector.collectNetflix(false);

        assertThat(result).isEqualTo(new TrendRefreshResult(TrendSource.NETFLIX_TV, WEEK, 3, 1, false));
        List<TrendChartEntry> saved = entries(TrendSource.NETFLIX_TV, WEEK);
        assertThat(saved).extracting(TrendChartEntry::getTitle).containsExactly("막다른 직장", "Movie Id Clash", "Unknown Show");
        assertThat(saved).extracting(TrendChartEntry::getContentId).containsExactly(drama.getContentId(), null, null);
        assertThat(saved).extracting(TrendChartEntry::getIsKorean).containsExactly(true, false, null);
        assertThat(saved.get(0).getTitleZh()).isEqualTo("简体");
        assertThat(saved.get(2).getTitleEn()).isEqualTo("Unknown Show");
        assertThat(saved.get(2).getWeeksInTop10()).isEqualTo(5);
    }

    @Test
    void Netflix_는_이미_받은_주면_TMDB_를_다시_부르지_않고_force_면_다시_받는다() {
        when(netflix.fetchLatestKoreaTv()).thenReturn(List.of(new WeeklyShow(WEEK, 1, "Show", null, 1)));
        collector.collectNetflix(false);

        TrendRefreshResult again = collector.collectNetflix(false);
        assertThat(again.skipped()).isTrue();
        verify(tmdb, org.mockito.Mockito.times(1)).findByEnglishTitle("Show");

        assertThat(collector.collectNetflix(true).skipped()).isFalse();
        assertThat(entries(TrendSource.NETFLIX_TV, WEEK)).hasSize(1);
    }

    @Test
    void Netflix_가_비어_있으면_아무것도_저장하지_않는다() {
        when(netflix.fetchLatestKoreaTv()).thenReturn(List.of());

        assertThat(collector.collectNetflix(false).skipped()).isTrue();
        assertThat(entryRepository.count()).isZero();
        verify(tmdb, never()).findByEnglishTitle(anyString());
    }

    private List<TrendChartEntry> entries(TrendSource source, LocalDate period) {
        em.clear();
        return entryRepository.findBySourceAndPeriodDateOrderByRankNoAsc(source, period);
    }

    private static ChartSong song(int rank, String trackId, String title, String artistId, String artistName) {
        return new ChartSong(rank, trackId, title, artistId, artistName, null, null);
    }

    private Content content(String subcategoryCode, Long tmdbId) {
        if (category == null) {
            category = em.persist(Category.builder().code("ALL").build());
        }
        Subcategory subcategory = em.persist(Subcategory.builder().category(category).code(subcategoryCode).build());
        return em.persist(Content.builder().subcategory(subcategory).tmdbId(tmdbId).build());
    }
}
