package com.init.kwave.video.dto;

import com.init.kwave.filming.dto.FilmingLocationResponse;
import com.init.kwave.foodscene.dto.VideoFoodResponse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record VideoResponse(
        Integer contentId,
        String type,
        String title,
        String description,
        String resolvedLanguage,
        String culturalBackground,
        LocalDate releaseDate,
        BigDecimal voteAverage,
        Integer voteCount,
        // 요청 언어 감독 이름 (번역이 없거나 한국어 요청이면 원문)
        String director,
        // 원문 감독 이름 (대부분 한국어)
        String originalDirector,
        String posterUrl,
        String posterThumbUrl,
        Integer seasonCount,
        Integer totalEpisodes,
        List<SeasonResponse> seasons,
        List<String> genres,
        List<String> genreCodes,
        List<ActorResponse> actors,
        List<FamousLineResponse> famousLines,
        List<OstResponse> osts,
        long ostCount,
        List<RelatedContentResponse> relatedContents,
        long relatedCount,
        // 이 작품에 나온 음식과 장면 설명 (작품 속 음식 연결 FOOD_IN), 없으면 빈 목록
        List<VideoFoodResponse> foods,
        // 넷플릭스·디즈니+ 작품 페이지로 바로 가는 주소 (#153), 없으면 빈 목록
        List<OttLinkResponse> ottLinks,
        // 유튜브 예고편 (#163), 없으면 null
        TrailerResponse trailer,
        // 촬영지 (#173). 사진 있는 곳 먼저, 없으면 빈 목록
        List<FilmingLocationResponse> filmingLocations
) {
}
