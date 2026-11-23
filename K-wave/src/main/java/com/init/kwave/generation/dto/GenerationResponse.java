package com.init.kwave.generation.dto;

import com.init.kwave.artist.dto.ArtistResponse;

import java.util.List;

// 세대 카드 하나: 세대 코드(artist.generation 값), 기간, 소개, 그 세대 아티스트 수와 인기순 대표 아티스트
public record GenerationResponse(
        String generation,
        // 요청 언어 세대 이름 (en 4th Gen, ja 第4世代, zh 第四代)
        String generationName,
        int startYear,
        // 진행 중인 세대는 null
        Integer endYear,
        String period,
        String description,
        long artistCount,
        List<ArtistResponse> representativeArtists
) {
}
