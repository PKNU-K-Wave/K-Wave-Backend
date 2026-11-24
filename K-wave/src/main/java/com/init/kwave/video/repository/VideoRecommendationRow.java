package com.init.kwave.video.repository;

import java.math.BigDecimal;

// 카테고리 추천 점수 계산·정렬에 필요한 영상 컬럼만 담는다 (응답은 상위 결과만 엔티티로 다시 읽어 만든다)
public record VideoRecommendationRow(
        Integer contentId,
        String title,
        String director,
        // 영상 종류 코드 (MOVIE, DRAMA)
        String type,
        BigDecimal voteAverage,
        Integer voteCount
) {
}
