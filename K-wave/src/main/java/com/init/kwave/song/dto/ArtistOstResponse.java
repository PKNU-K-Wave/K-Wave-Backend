package com.init.kwave.song.dto;

import com.init.kwave.song.repository.ArtistOstRow;

import java.util.Map;

// 같은 가수의 다른 OST 곡 하나와 그 곡이 나온 영상
public record ArtistOstResponse(
        Integer songId,
        Integer contentId,
        String title,
        String albumImgUrl,
        OstVideoResponse video
) {
    // 조회 행과 번역 제목으로 응답을 만든다
    public static ArtistOstResponse from(ArtistOstRow row, Map<Integer, String> titles) {
        OstVideoResponse video = OstVideoResponse.of(row.videoContentId(), row.videoType(), row.videoTitle(),
                row.videoReleaseDate(), row.videoPosterUrl(), titles);
        return new ArtistOstResponse(row.songId(), row.songContentId(),
                titles.getOrDefault(row.songContentId(), row.songTitle()), row.albumImgUrl(), video);
    }
}
