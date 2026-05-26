package com.init.kwave.content.dto;

import java.util.List;

public record ContentResponse(
        Integer contentId,
        String title,
        String description,
        SubcategoryResponse subcategory,
        List<ContentRelationResponse> relations
) {
}
