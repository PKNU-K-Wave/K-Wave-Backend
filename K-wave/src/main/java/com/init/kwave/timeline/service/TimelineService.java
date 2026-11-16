package com.init.kwave.timeline.service;

import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.service.SongService;
import com.init.kwave.timeline.dto.YearCountResponse;
import com.init.kwave.timeline.dto.YearResponse;
import com.init.kwave.video.dto.VideoSummaryResponse;
import com.init.kwave.video.service.VideoService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.TreeSet;

// 연도 하나를 기준으로 곡·영상·아티스트 조회 결과를 묶는다
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TimelineService {

    private final SongService songService;
    private final VideoService videoService;
    private final ArtistService artistService;

    /** 그해 인기곡·화제작·데뷔 아티스트를 각각 limit 개까지 조회한다. 데이터가 없는 연도는 빈 목록 **/
    public YearResponse getYear(int year, int limit, String language) {
        Page<SongResponse> songs = songService.getPopularSongsOfYear(year, limit, language);
        Page<VideoSummaryResponse> videos = videoService.getPopularVideosOfYear(year, limit, language);
        return new YearResponse(
                year,
                songs.getTotalElements(),
                videos.getTotalElements(),
                songs.getContent(),
                videos.getContent(),
                artistService.getDebutArtists(year, limit, language));
    }

    /** 곡이나 영상이 하나라도 있는 연도와 연도별 개수 (연도 오름차순) **/
    public List<YearCountResponse> getYears() {
        Map<Integer, Long> songCounts = songService.countSongsByYear();
        Map<Integer, Long> videoCounts = videoService.countVideosByYear();
        TreeSet<Integer> years = new TreeSet<>(songCounts.keySet());
        years.addAll(videoCounts.keySet());
        return years.stream()
                .map(year -> new YearCountResponse(year, songCounts.getOrDefault(year, 0L), videoCounts.getOrDefault(year, 0L)))
                .toList();
    }
}
