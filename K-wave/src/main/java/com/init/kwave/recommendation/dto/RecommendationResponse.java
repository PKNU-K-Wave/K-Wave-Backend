package com.init.kwave.recommendation.dto;

import com.init.kwave.common.util.ImageUrls;

import java.math.BigDecimal;
import java.util.List;

public record RecommendationResponse(
        String id,
        String contentType,
        Integer domainId,
        Integer contentId,
        String title,
        String subtitle,
        String imageUrl,
        String thumbnailUrl,
        List<String> tags,
        String description,
        int score,
        List<String> reasons,
        BigDecimal voteAverage,
        Integer voteCount
) {

    // 썸네일·평점이 생기기 전의 생성자 (챗봇 등 기존 호출부 호환). 썸네일은 이미지 주소에서 만들고 평점은 비운다
    public RecommendationResponse(String id, String contentType, Integer domainId, Integer contentId, String title,
                                  String subtitle, String imageUrl, List<String> tags, String description, int score,
                                  List<String> reasons) {
        this(id, contentType, domainId, contentId, title, subtitle, imageUrl, ImageUrls.posterThumb(imageUrl),
                tags, description, score, reasons, null, null);
    }
}
