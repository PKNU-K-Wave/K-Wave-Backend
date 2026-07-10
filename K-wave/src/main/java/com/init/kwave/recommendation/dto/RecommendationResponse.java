package com.init.kwave.recommendation.dto;

import java.util.List;

public record RecommendationResponse(
        String id,
        String contentType,
        Integer domainId,
        Integer contentId,
        String title,
        String subtitle,
        String imageUrl,
        List<String> tags,
        String description,
        int score,
        List<String> reasons
) {
}
