package com.init.kwave.content.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.content.dto.ContentResponse;
import com.init.kwave.content.service.ContentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "콘텐츠", description = "콘텐츠 공통 조회 (언어 대체 포함)")
@RequestMapping("/api/v1/contents")
@RequiredArgsConstructor
public class ContentController {

    private final ContentService contentService;

    // 콘텐츠 단건을 조회해 공통 응답 포맷으로 감싸 반환한다
    @GetMapping("/{contentId}")
    public ResponseEntity<ApiResponse<ContentResponse>> getContent(
            @PathVariable Integer contentId,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(contentService.getContent(contentId, SupportedLanguage.normalize(lang, SupportedLanguage.KOREAN))));
    }
}
