package com.init.kwave.search.dto;

public record SearchResultResponse(
        String resultType,   // "ARTIST" | "SONG" | "VIDEO"
        String subtype,      // VIDEO 인 경우 subcategory code(MOVIE/DRAMA 등), 그 외에는 null
        Integer domainId,    // artistId | songId | videoId(=contentId)
        Integer contentId,
        String title,
        String subtitle,
        String imageUrl
) {
}
