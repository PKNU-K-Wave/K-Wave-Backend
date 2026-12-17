package com.init.kwave.video.dto;

import com.init.kwave.video.entity.VideoTrailer;

// 작품 상세의 유튜브 예고편 (youtubeKey: watch?v= 뒤 11자, kind: Trailer · Teaser, language: en · ko, name: 영상 이름)
public record TrailerResponse(String youtubeKey, String kind, String language, String name) {

    // 엔티티를 응답으로 바꾼다
    public static TrailerResponse from(VideoTrailer trailer) {
        return new TrailerResponse(trailer.getYoutubeKey(), trailer.getKind(), trailer.getLanguage(), trailer.getName());
    }
}
