package com.init.kwave.content.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.content.dto.RelationDerivationResult;
import com.init.kwave.content.service.ContentRelationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/import/relations")
@RequiredArgsConstructor
public class RelationImportController {

    private final ContentRelationService contentRelationService;

    // video_actor 기반으로 같은 배우 출연작 사이의 CO_STAR 관계를 도출해 적재한다
    @PostMapping("/co-star")
    public ResponseEntity<ApiResponse<RelationDerivationResult>> importCoStar() {
        RelationDerivationResult result = contentRelationService.deriveCoStarRelations();
        return ResponseEntity.ok(ApiResponse.ok(result, "CO_STAR 관계 적재 완료"));
    }
}
