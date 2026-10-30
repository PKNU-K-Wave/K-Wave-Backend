package com.init.kwave.recommendation.dto;

import com.init.kwave.recommendation.personal.RecommendationComposer.RecommendedItem;
import com.init.kwave.recommendation.personal.RecommendationType;

import java.util.List;
import java.util.Locale;

// 개인화 추천 카드 한 장. 영상·곡·아티스트 공통 형태
public record PersonalRecommendationResponse(
        Integer contentId,
        // movie, drama, song, artist
        String type,
        String title,
        // 곡일 때 가수 이름, 그 외 null
        String artistName,
        String imageUrl,
        // 영상은 공통 장르 코드, 곡은 대표 장르, 아티스트는 장르 목록
        List<String> genres,
        double score,
        // TASTE(찜한 장르 기반) / EXPLORE(새로운 장르) / POPULAR(인기)
        String reason,
        // reason 이 TASTE 일 때 근거가 된 장르, 그 외 null
        String reasonGenre
) {
    public static PersonalRecommendationResponse of(
            RecommendedItem item,
            RecommendationType type,
            String title,
            String artistName,
            String imageUrl,
            List<String> genres
    ) {
        return new PersonalRecommendationResponse(
                item.candidate().contentId(),
                type.name().toLowerCase(Locale.ROOT),
                title,
                artistName,
                imageUrl,
                genres,
                Math.round(item.score() * 1000) / 1000.0,
                item.reason().name(),
                item.genre()
        );
    }
}
