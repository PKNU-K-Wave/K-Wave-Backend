package com.init.kwave.video.dto;

import java.time.LocalDate;

// 작품 상세에 붙는 OST 곡 한 건 (프론트가 추가 조회 없이 곡 카드를 렌더링)
public record OstResponse(
        Integer songId,
        Integer contentId,
        String title,
        Integer artistId,
        String artistName,
        String albumImgUrl,
        LocalDate releaseDate
) {
}
