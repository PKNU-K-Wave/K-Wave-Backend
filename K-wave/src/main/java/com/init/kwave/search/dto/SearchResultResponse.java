package com.init.kwave.search.dto;

import com.init.kwave.common.util.ImageUrls;

public record SearchResultResponse(
        String resultType,   // "ARTIST" | "SONG" | "VIDEO" | "FOOD"
        String subtype,      // VIDEO 는 subcategory code(MOVIE/DRAMA 등), FOOD 는 음식 분류 code(RICE 등), 그 외에는 null
        Integer domainId,    // artistId | songId | videoId(=contentId) | foodId(=contentId)
        Integer contentId,
        String title,
        String subtitle,
        String imageUrl,
        String thumbnailUrl     // 카드용 작은 이미지 (TMDB 원본이면 w342, 그 외는 원래 주소)
) {

    // 썸네일이 생기기 전의 생성자 (기존 호출부 호환). 썸네일은 이미지 주소에서 만든다
    public SearchResultResponse(String resultType, String subtype, Integer domainId, Integer contentId,
                                String title, String subtitle, String imageUrl) {
        this(resultType, subtype, domainId, contentId, title, subtitle, imageUrl, ImageUrls.posterThumb(imageUrl));
    }
}
