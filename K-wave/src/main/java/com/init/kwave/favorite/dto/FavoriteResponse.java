package com.init.kwave.favorite.dto;

import java.time.LocalDateTime;

// 찜 목록 카드 하나. contentType 은 "movie"/"drama"/"song"/"idol",
// domainId 는 해당 도메인 자신의 PK(videoId==contentId, songId, artistId)다.
public record FavoriteResponse(
        Integer contentId,
        String contentType,
        Integer domainId,
        String title,
        String subtitle,
        String imageUrl,
        LocalDateTime createdAt
) {
}
