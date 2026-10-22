package com.init.kwave.video.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.video.dto.VideoListFilter;
import com.init.kwave.video.dto.VideoRankResponse;
import com.init.kwave.video.dto.VideoResponse;
import com.init.kwave.video.dto.VideoSummaryResponse;
import com.init.kwave.video.service.VideoService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/videos")
@RequiredArgsConstructor
public class VideoController {

    private static final int MAX_PAGE_SIZE = 50;
    // 너무 깊은 페이지(offset 오버플로·과도한 스캔)를 막는 상한
    private static final long MAX_OFFSET = 10_000;
    private static final String DEFAULT_SORT = "voteAverage";
    private static final Set<String> ALLOWED_SORTS = Set.of("voteAverage", "voteCount", "releaseDate");

    private final VideoService videoService;

    @GetMapping
    public ResponseEntity<ApiResponse<Page<VideoSummaryResponse>>> getVideos(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String genre,
            @RequestParam(required = false) Integer yearFrom,
            @RequestParam(required = false) Integer yearTo,
            @RequestParam(required = false) Integer minVoteCount,
            @RequestParam(defaultValue = "en") String lang,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = DEFAULT_SORT) String sort
    ) {
        int pageSize = clampSize(size);
        validatePage(page, pageSize);
        Pageable pageable = PageRequest.of(page, pageSize, sortOf(sort));
        return ResponseEntity.ok(ApiResponse.ok(videoService.getVideos(new VideoListFilter(type, genre, yearFrom, yearTo, minVoteCount), lang, pageable)));
    }

    // 평점 랭킹 상위 N건을 조회한다 (최소 투표수 이상)
    @GetMapping("/top")
    public ResponseEntity<ApiResponse<List<VideoRankResponse>>> getTopVideos(
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(defaultValue = "100") int minVoteCount,
            @RequestParam(defaultValue = "en") String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                videoService.getTopVideos(type, clampSize(limit), minVoteCount, lang)));
    }

    // 비디오 단건을 조회해 공통 응답 포맷으로 감싸 반환한다
    @GetMapping("/{contentId}")
    public ResponseEntity<ApiResponse<VideoResponse>> getVideo(
            @PathVariable Integer contentId,
            @RequestParam(defaultValue = "en") String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(videoService.getVideo(contentId, lang)));
    }

    // page 가 음수이거나 page × size 가 상한을 넘으면 400 으로 거절한다
    private void validatePage(int page, int pageSize) {
        if (page < 0) {
            throw new IllegalArgumentException("page 는 0 이상이어야 합니다");
        }
        if ((long) page * pageSize > MAX_OFFSET) {
            throw new IllegalArgumentException("page × size 는 " + MAX_OFFSET + " 이하여야 합니다");
        }
    }

    // size 를 1~50 범위로 제한한다
    private int clampSize(int size) {
        if (size < 1) return 1;
        return Math.min(size, MAX_PAGE_SIZE);
    }

    // 허용된 정렬 필드만 받고, 그 외에는 기본값으로 대체한다 (모두 내림차순)
    private Sort sortOf(String sort) {
        String property = ALLOWED_SORTS.contains(sort) ? sort : DEFAULT_SORT;
        return Sort.by(Sort.Direction.DESC, property).and(Sort.by("contentId"));
    }
}
