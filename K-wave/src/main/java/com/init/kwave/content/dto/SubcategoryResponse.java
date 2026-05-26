package com.init.kwave.content.dto;

public record SubcategoryResponse(
        Integer subcategoryId,
        String code,
        String name,
        CategoryResponse category
) {
}
