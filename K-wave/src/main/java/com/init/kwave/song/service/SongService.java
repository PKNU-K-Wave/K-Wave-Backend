package com.init.kwave.song.service;

import com.init.kwave.common.response.YearCountRow;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.song.dto.ArtistOstResponse;
import com.init.kwave.song.dto.OstVideoResponse;
import com.init.kwave.song.dto.SongOstConnectionsResponse;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.ArtistOstRow;
import com.init.kwave.song.repository.OstVideoRow;
import com.init.kwave.song.repository.SongOstRepository;
import com.init.kwave.song.repository.SongOstVideoRow;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.song.repository.SongSpecifications;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SongService {

    private final SongRepository songRepository;
    private final TranslatedTitleLoader translatedTitleLoader;
    private final SongOstRepository songOstRepository;

    // 같은 가수의 다른 OST 를 최대 몇 개까지 돌려줄지 (가장 많은 가수가 21편이라 사실상 전부)
    static final int ARTIST_OST_LIMIT = 30;

    /** 곡 목록을 페이지 단위로 조회한다 (genreMain 이 있으면 그 대표 장르만, 제목·아티스트 이름은 요청 언어, 번역이 없으면 한국어) **/
    public Page<SongResponse> getSongs(Pageable pageable, String genreMain, String moodMain, String language) {
        return getSongs(pageable, genreMain, moodMain, false, language);
    }

    public Page<SongResponse> getSongs(Pageable pageable, String genreMain, String moodMain, boolean ostOnly, String language) {
        Specification<Song> spec = SongSpecifications.all();
        if (ostOnly) spec = spec.and(SongSpecifications.isOst());
        if (moodMain != null) spec = spec.and(SongSpecifications.hasMoodMain(moodMain));
        if (genreMain != null) {
            spec = spec.and(SongSpecifications.hasGenreMain(genreMain));
        }
        // 인기순은 청취자 수가 없는 곡을 뒤로 보내야 해서 정렬을 Specification 이 직접 붙인다
        Sort.Order popularity = pageable.getSort().getOrderFor("lastfmListeners");
        if (popularity != null) {
            spec = spec.and(SongSpecifications.orderByPopularity(popularity.isAscending()));
            pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        }
        Page<Song> songs = songRepository.findAll(spec, pageable);
        Map<Integer, String> titles =
                translatedTitleLoader.titles(SongResponse.titleContentIds(songs.getContent()), language);
        return songs.map(song -> SongResponse.from(song, titles, language));
    }

    /** 그해 발매된 곡을 Last.fm 청취자 순으로 limit 곡까지 조회한다 (청취자 수 없는 곡은 뒤로, 전체 개수는 totalElements) **/
    public Page<SongResponse> getChatSongs(Pageable pageable, String genre, String mood, boolean ost,
                                          List<String> excludedMoods, Integer year, String language) {
        if (excludedMoods.isEmpty() && year == null) return getSongs(pageable, genre, mood, ost, language);
        Specification<Song> spec = SongSpecifications.all();
        if (genre != null) spec = spec.and(SongSpecifications.hasGenreMain(genre));
        if (mood != null) spec = spec.and(SongSpecifications.hasMoodMain(mood));
        if (ost) spec = spec.and(SongSpecifications.isOst());
        if (year != null) spec = spec.and(SongSpecifications.releasedInYear(year));
        if (!excludedMoods.isEmpty()) spec = spec.and((root, query, cb) ->
                cb.and(cb.isNotNull(root.get("moodMain")), cb.not(root.get("moodMain").in(excludedMoods))));
        spec = spec.and(SongSpecifications.orderByPopularity(false));
        Page<Song> result = songRepository.findAll(spec, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
        Map<Integer, String> titles = translatedTitleLoader.titles(SongResponse.titleContentIds(result.getContent()), language);
        return result.map(song -> SongResponse.from(song, titles, language));
    }

    /** 조건(장르·분위기·OST·발매 연도 범위)에 맞는 곡을 Last.fm 청취자 순으로 (챗봇 AI 엔진의 곡 추천, "옛날 노래" 등) **/
    public Page<SongResponse> getSongsInYears(int limit, String genre, String mood, boolean ost,
                                              Integer fromYear, Integer toYear, String language) {
        Specification<Song> spec = SongSpecifications.all();
        if (genre != null) spec = spec.and(SongSpecifications.hasGenreMain(genre));
        if (mood != null) spec = spec.and(SongSpecifications.hasMoodMain(mood));
        if (ost) spec = spec.and(SongSpecifications.isOst());
        if (fromYear != null || toYear != null) spec = spec.and(SongSpecifications.releasedBetweenYears(fromYear, toYear));
        spec = spec.and(SongSpecifications.orderByPopularity(false));
        Page<Song> result = songRepository.findAll(spec, PageRequest.of(0, limit));
        Map<Integer, String> titles = translatedTitleLoader.titles(SongResponse.titleContentIds(result.getContent()), language);
        return result.map(song -> SongResponse.from(song, titles, language));
    }

    /** 그해 발매된 곡을 Last.fm 청취자 순으로 조회한다. */
    public Page<SongResponse> getPopularSongsOfYear(int year, int limit, String language) {
        Specification<Song> spec = SongSpecifications.releasedInYear(year)
                .and(SongSpecifications.orderByPopularity(false));
        Page<Song> songs = songRepository.findAll(spec, PageRequest.of(0, limit));
        Map<Integer, String> titles =
                translatedTitleLoader.titles(SongResponse.titleContentIds(songs.getContent()), language);
        return songs.map(song -> SongResponse.from(song, titles, language));
    }

    /** 발매 연도별 곡 수 (연도 오름차순) **/
    public Map<Integer, Long> countSongsByYear() {
        return toYearCounts(songRepository.countByReleaseYear());
    }

    private static Map<Integer, Long> toYearCounts(List<YearCountRow> rows) {
        Map<Integer, Long> counts = new LinkedHashMap<>();
        rows.forEach(row -> counts.put(row.getReleaseYear(), row.getTotal()));
        return counts;
    }

    /** 노래 상세 조회 **/
    public SongResponse getSong(Integer songId, String language) {

        Song song = songRepository.findById(songId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 노래입니다."));

        Map<Integer, String> titles = translatedTitleLoader.titles(SongResponse.titleContentIds(List.of(song)), language);
        return SongResponse.from(song, titles, language);
    }

    /** 곡 여러 개를 준 순서대로 (없는 곡은 빠짐). 제목·가수 이름은 요청 언어, 번역이 없으면 한국어 **/
    public List<SongResponse> getSongsInOrder(List<Integer> songIds, String language) {
        if (songIds.isEmpty()) {
            return List.of();
        }
        Map<Integer, Song> byId = new HashMap<>();
        songRepository.findBySongIdIn(songIds).forEach(song -> byId.put(song.getSongId(), song));
        List<Song> songs = songIds.stream().map(byId::get).filter(Objects::nonNull).toList();
        Map<Integer, String> titles = translatedTitleLoader.titles(SongResponse.titleContentIds(songs), language);
        return songs.stream().map(song -> SongResponse.from(song, titles, language)).toList();
    }

    /** 곡 contentId 별로 그 곡이 OST 로 나온 영상들 (최근 작품 먼저, 제목은 요청 언어). OST 가 아닌 곡은 빠짐 **/
    public Map<Integer, List<OstVideoResponse>> getOstVideosOfSongs(Collection<Integer> songContentIds, String language) {
        if (songContentIds.isEmpty()) {
            return Map.of();
        }
        List<SongOstVideoRow> rows = songOstRepository.findOstVideosOfSongs(songContentIds.stream().distinct().toList());
        Map<Integer, String> titles = translatedTitleLoader.titles(rows.stream().map(SongOstVideoRow::contentId).toList(), language);
        Map<Integer, List<OstVideoResponse>> videos = new LinkedHashMap<>();
        for (SongOstVideoRow row : rows) {
            videos.computeIfAbsent(row.songContentId(), key -> new ArrayList<>()).add(
                    OstVideoResponse.of(row.contentId(), row.type(), row.title(), row.releaseDate(), row.posterUrl(), titles));
        }
        return videos;
    }

    /** 곡의 OST 연결: 이 곡이 나온 영상 + 같은 가수의 다른 OST 곡과 영상 (OST 가 아닌 곡도 가수 OST 는 돌려준다) **/
    public SongOstConnectionsResponse getOstConnections(Integer songId, String language) {
        Song song = songRepository.findById(songId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 노래입니다."));
        List<OstVideoRow> videos = songOstRepository.findOstVideos(song.getContent().getContentId());
        List<ArtistOstRow> artistOsts = song.getArtist() == null ? List.of()
                : songOstRepository.findArtistOsts(song.getArtist().getArtistId(), songId, PageRequest.of(0, ARTIST_OST_LIMIT));
        Map<Integer, String> titles = translatedTitleLoader.titles(ostTitleContentIds(videos, artistOsts), language);
        return new SongOstConnectionsResponse(
                videos.stream().map(v -> OstVideoResponse.of(v.contentId(), v.type(), v.title(), v.releaseDate(), v.posterUrl(), titles)).toList(),
                artistOsts.stream().map(row -> ArtistOstResponse.from(row, titles)).toList());
    }

    // 번역 제목을 찾을 contentId: 영상들과 가수의 OST 곡·영상
    private static List<Integer> ostTitleContentIds(List<OstVideoRow> videos, List<ArtistOstRow> artistOsts) {
        List<Integer> ids = new ArrayList<>(videos.stream().map(OstVideoRow::contentId).toList());
        artistOsts.forEach(row -> {
            ids.add(row.songContentId());
            ids.add(row.videoContentId());
        });
        return ids;
    }
}
