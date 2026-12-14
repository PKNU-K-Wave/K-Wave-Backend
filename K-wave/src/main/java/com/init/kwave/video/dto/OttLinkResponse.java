package com.init.kwave.video.dto;

import com.init.kwave.video.entity.VideoOttLink;

// 작품 상세의 OTT 바로가기 한 개 (provider: netflix · disney, url: 그 OTT 작품 페이지)
public record OttLinkResponse(String provider, String url) {

    // 엔티티를 응답으로 바꾼다
    public static OttLinkResponse from(VideoOttLink link) {
        return new OttLinkResponse(link.getProvider(), link.getUrl());
    }
}
