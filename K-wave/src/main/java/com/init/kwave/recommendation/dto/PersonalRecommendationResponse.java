package com.init.kwave.recommendation.dto;

import com.init.kwave.recommendation.personal.RecommendationComposer.RecommendedItem;
import com.init.kwave.recommendation.personal.RecommendationType;

import java.util.List;
import java.util.Locale;

// 개인화 추천 카드 한 장. 영상·곡·아티스트 공통 형태
public record PersonalRecommendationResponse(
        Integer contentId,
        // movie, drama, song, artist, food
        String type,
        String title,
        // 곡일 때 가수 이름, 그 외 null
        String artistName,
        String imageUrl,
        // 영상은 공통 장르 코드, 곡은 대표 장르, 아티스트는 장르 목록
        List<String> genres,
        double score,
        // TASTE(찜한 장르 기반) / EXPLORE(새로운 장르) / POPULAR(인기)
        // FROM_VIDEO(찜한 작품에 나온 음식) / FROM_FOOD(찜한 음식이 나온 작품)
        String reason,
        // reason 이 TASTE 일 때 근거가 된 장르, 그 외 null (음식은 분류 코드)
        String reasonGenre,
        // reason 이 FROM_VIDEO·FROM_FOOD 일 때 근거가 된 찜(작품·음식)의 contentId·요청 언어 이름·장면 설명, 그 외 null
        Integer reasonContentId,
        String reasonTitle,
        String reasonScene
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
                item.genre(),
                null,
                null,
                null
        );
    }

    // 작품 속 음식 연결로 추천한 카드에 근거(찜한 작품·음식과 장면)를 붙인다
    public PersonalRecommendationResponse withLink(Integer linkedContentId, String linkedTitle, String scene) {
        return new PersonalRecommendationResponse(contentId, type, title, artistName, imageUrl, genres, score,
                reason, reasonGenre, linkedContentId, linkedTitle, scene);
    }
}
