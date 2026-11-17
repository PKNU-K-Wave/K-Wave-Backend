package com.init.kwave.trend.service;

import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.repository.ContentRepository;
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
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// 외부 차트를 받아 우리 곡·아티스트·영상과 연결한 뒤 저장한다
@Service
public class TrendChartCollector {

    static final int APPLE_LIMIT = 10;
    // TMDB TV ID 는 영화 ID 와 번호가 겹칠 수 있어 드라마로 들어온 content 만 연결한다
    private static final String DRAMA = "DRAMA";

    private final AppleMusicChartClient appleMusic;
    private final NetflixTop10Client netflix;
    private final TmdbTvClient tmdb;
    private final SongRepository songRepository;
    private final ArtistRepository artistRepository;
    private final ContentRepository contentRepository;
    private final TrendChartEntryRepository entryRepository;
    private final TrendChartWriter writer;
    private final Clock clock;

    public TrendChartCollector(AppleMusicChartClient appleMusic, NetflixTop10Client netflix, TmdbTvClient tmdb,
                               SongRepository songRepository, ArtistRepository artistRepository,
                               ContentRepository contentRepository, TrendChartEntryRepository entryRepository,
                               TrendChartWriter writer, Clock trendClock) {
        this.appleMusic = appleMusic;
        this.netflix = netflix;
        this.tmdb = tmdb;
        this.songRepository = songRepository;
        this.artistRepository = artistRepository;
        this.contentRepository = contentRepository;
        this.entryRepository = entryRepository;
        this.writer = writer;
        this.clock = trendClock;
    }

    /**
     * 오늘(KST) Apple Music 한국 인기곡을 저장한다. 같은 날 다시 받으면 덮어쓴다.
     * 곡은 iTunes track id, 아티스트는 iTunes artist id 가 같을 때만 연결한다 (제목만 같은 다른 곡 오매칭 방지)
     **/
    public TrendRefreshResult collectAppleMusic() {
        List<ChartSong> songs = appleMusic.fetchKoreaTopSongs(APPLE_LIMIT);
        LocalDate today = LocalDate.now(clock);
        if (songs.isEmpty()) {
            return new TrendRefreshResult(TrendSource.APPLE_MUSIC, today, 0, 0, true);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        List<TrendChartEntry> entries = new ArrayList<>();
        int linked = 0;
        for (ChartSong song : songs) {
            Integer songId = first(song.trackId() == null ? List.of() : songRepository.findIdsByItunesTrackId(song.trackId()));
            Integer artistId = first(song.artistId() == null ? List.of() : artistRepository.findIdsByItunesId(song.artistId()));
            if (songId != null || artistId != null) {
                linked++;
            }
            entries.add(TrendChartEntry.builder()
                    .source(TrendSource.APPLE_MUSIC).periodDate(today).rankNo(song.rank())
                    .title(song.title()).subtitle(song.artistName())
                    .imageUrl(song.artworkUrl()).externalUrl(song.url()).externalId(song.trackId())
                    .songId(songId).artistId(artistId).fetchedAt(now)
                    .build());
        }
        writer.replace(TrendSource.APPLE_MUSIC, today, entries);
        return new TrendRefreshResult(TrendSource.APPLE_MUSIC, today, entries.size(), linked, false);
    }

    /**
     * Netflix 한국 TV Top 10 최신 주를 저장한다. 이미 저장한 주면 다시 받지 않는다 (force 면 다시 받는다).
     * TMDB 로 한국어 원제·포스터·번역·제작 국가를 붙이고, TMDB ID 가 같은 드라마가 있으면 연결한다
     **/
    public TrendRefreshResult collectNetflix(boolean force) {
        List<WeeklyShow> shows = netflix.fetchLatestKoreaTv();
        if (shows.isEmpty()) {
            return new TrendRefreshResult(TrendSource.NETFLIX_TV, null, 0, 0, true);
        }
        LocalDate week = shows.get(0).week();
        if (!force && entryRepository.existsBySourceAndPeriodDate(TrendSource.NETFLIX_TV, week)) {
            return new TrendRefreshResult(TrendSource.NETFLIX_TV, week, 0, 0, true);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        List<TrendChartEntry> entries = new ArrayList<>();
        int linked = 0;
        for (WeeklyShow show : shows) {
            Optional<TvInfo> info = tmdb.findByEnglishTitle(show.showTitle());
            Integer contentId = info
                    .flatMap(tv -> contentRepository.findContentIdByTmdbIdAndSubcategoryCode(tv.tmdbId(), DRAMA))
                    .orElse(null);
            if (contentId != null) {
                linked++;
            }
            entries.add(TrendChartEntry.builder()
                    .source(TrendSource.NETFLIX_TV).periodDate(week).rankNo(show.rank())
                    .title(info.map(TvInfo::titleKo).orElse(show.showTitle()))
                    .titleEn(info.map(TvInfo::titleEn).orElse(show.showTitle()))
                    .titleJa(info.map(TvInfo::titleJa).orElse(null))
                    .titleZh(info.map(TvInfo::titleZh).orElse(null))
                    .subtitle(show.seasonTitle())
                    .imageUrl(info.map(TvInfo::posterUrl).orElse(null))
                    .externalId(info.map(tv -> String.valueOf(tv.tmdbId())).orElse(null))
                    .weeksInTop10(show.weeksInTop10())
                    .isKorean(info.map(TvInfo::korean).orElse(null))
                    .contentId(contentId).fetchedAt(now)
                    .build());
        }
        writer.replace(TrendSource.NETFLIX_TV, week, entries);
        return new TrendRefreshResult(TrendSource.NETFLIX_TV, week, entries.size(), linked, false);
    }

    private static Integer first(List<Integer> ids) {
        return ids.isEmpty() ? null : ids.get(0);
    }
}
