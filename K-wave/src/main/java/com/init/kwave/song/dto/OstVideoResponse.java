package com.init.kwave.song.dto;

import com.init.kwave.common.util.ImageUrls;

import java.time.LocalDate;
import java.util.Map;

// OST 가 나온 영상 요약 (제목은 요청 언어, 번역이 없으면 원문)
public record OstVideoResponse(
        Integer contentId,
        String type,
        String title,
        Integer year,
        String posterUrl,
        String posterThumbUrl
) {
    // 영상 행과 번역 제목으로 응답을 만든다
    public static OstVideoResponse of(Integer contentId, String type, String title, LocalDate releaseDate,
                                      String posterUrl, Map<Integer, String> titles) {
        return new OstVideoResponse(contentId, type, titles.getOrDefault(contentId, title),
                releaseDate == null ? null : releaseDate.getYear(), posterUrl, ImageUrls.posterThumb(posterUrl));
    }
}
