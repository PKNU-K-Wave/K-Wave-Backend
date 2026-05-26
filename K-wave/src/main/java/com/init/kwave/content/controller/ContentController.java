package com.init.kwave.content.controller;

import com.init.kwave.content.dto.ContentResponse;
import com.init.kwave.content.service.ContentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/contents")
@RequiredArgsConstructor
public class ContentController {

    private final ContentService contentService;

    @GetMapping("/{contentId}")
    public ResponseEntity<ContentResponse> getContent(
            @PathVariable Integer contentId,
            @RequestParam(defaultValue = "ko") String lang
    ) {
        return ResponseEntity.ok(contentService.getContent(contentId, lang));
    }
}
