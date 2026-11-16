package com.init.kwave.timeline.dto;

import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.video.dto.VideoSummaryResponse;

import java.util.List;

// 연도 타임머신 응답: 그해 인기곡(청취자 순)·화제작(투표 수 순)·데뷔 아티스트와 그해 곡·영상 전체 개수
public record YearResponse(
        int year,
        long songCount,
        long videoCount,
        List<SongResponse> songs,
        List<VideoSummaryResponse> videos,
        List<ArtistResponse> debutArtists
) {
}
