package com.init.kwave.video.dto;

import java.util.List;

// 작품 상세의 연관 콘텐츠 카드 한 장을 표현한다 (프론트가 추가 조회 없이 바로 렌더링)
public record RelatedContentResponse(
        Integer contentId,
        String type,
        String title,
        String posterUrl,
        String posterThumbUrl,
        String relationType,
        List<SharedActorResponse> sharedActors
) {
}
