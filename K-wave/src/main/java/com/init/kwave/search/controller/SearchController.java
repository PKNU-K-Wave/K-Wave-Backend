package com.init.kwave.search.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.search.dto.SearchResultResponse;
import com.init.kwave.search.service.SearchService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "검색", description = "아티스트·곡·영상 통합 검색")
@RequestMapping("/api/v1/search")
@RequiredArgsConstructor
public class SearchController {

    private static final int MAX_PAGE_SIZE = 50;

    private final SearchService searchService;

    // 아티스트/노래/영상 통합 검색.
    // q: 검색어(저장된 모든 번역 제목을 대상으로 검색), lang: 응답에 표시할 제목 언어(기본 ko)
    // type: ARTIST/SONG/VIDEO 중 하나로 좁힐 수 있음(생략 시 전체)
    @GetMapping
    public ResponseEntity<ApiResponse<Page<SearchResultResponse>>> search(
            @RequestParam String q,
            @RequestParam(defaultValue = "ko") String lang,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(page, clampSize(size));
        return ResponseEntity.ok(ApiResponse.ok(searchService.search(q, lang, type, pageable)));
    }

    // size 를 1~50 범위로 제한한다
    private int clampSize(int size) {
        if (size < 1) return 1;
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
