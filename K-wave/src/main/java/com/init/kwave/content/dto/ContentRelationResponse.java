package com.init.kwave.content.dto;

public record ContentRelationResponse(
        Integer relationId,
        Integer sourceContentId,
        Integer targetContentId,
        String relationType
) {
}
