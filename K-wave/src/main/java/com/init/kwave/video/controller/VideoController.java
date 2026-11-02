package com.init.kwave.video.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.video.dto.GenreResponse;
import com.init.kwave.video.dto.OstResponse;
import com.init.kwave.video.dto.RelatedContentResponse;
import com.init.kwave.video.dto.VideoListFilter;
import com.init.kwave.video.dto.VideoRankResponse;
import com.init.kwave.video.dto.VideoResponse;
import com.init.kwave.video.dto.VideoSummaryResponse;
import com.init.kwave.video.service.GenreService;
import com.init.kwave.video.service.VideoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "영상", description = "K-Drama · K-Movie 목록·상세·랭킹·연관 작품·OST")
@RequestMapping("/api/v1/videos")
@RequiredArgsConstructor
public class VideoController {

    private static final int MAX_PAGE_SIZE = 50;
    // 랭킹 기본 제외 장르: 콘서트·K-POP 다큐 필름이 영화 랭킹 상위를 차지하지 않게 한다 (excludeGenres= 로 끌 수 있음)
    private static final List<String> TOP_DEFAULT_EXCLUDED_GENRES = List.of("DOCUMENTARY");
    // 너무 깊은 페이지(offset 오버플로·과도한 스캔)를 막는 상한
    private static final long MAX_OFFSET = 10_000;

    private final VideoService videoService;
    private final GenreService genreService;

    @GetMapping
    public ResponseEntity<ApiResponse<Page<VideoSummaryResponse>>> getVideos(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) List<String> genre,
            @RequestParam(required = false) Integer yearFrom,
            @RequestParam(required = false) Integer yearTo,
            @RequestParam(required = false) Integer minVoteCount,
            @RequestParam(required = false) Boolean hasOst,
            @RequestParam(required = false) List<String> excludeGenres,
            @RequestParam(required = false) String lang,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String direction
    ) {
        int pageSize = clampSize(size, "size");
        validatePage(page, pageSize);
        Pageable pageable = PageRequest.of(page, pageSize, VideoRequestParams.sort(sort, direction));
        VideoListFilter filter = new VideoListFilter(VideoRequestParams.type(type), genre, yearFrom, yearTo, minVoteCount, hasOst,
                excludeGenres);
        return ResponseEntity.ok(ApiResponse.ok(
                videoService.getVideos(filter, VideoRequestParams.language(lang), pageable)));
    }

    // 장르 필터 칩 목록 (공통 코드, 요청 언어 이름, 영상 수). type 을 주면 그 유형에 있는 장르만
    @GetMapping("/genres")
    public ResponseEntity<ApiResponse<List<GenreResponse>>> getGenres(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                genreService.listGenres(VideoRequestParams.type(type), VideoRequestParams.language(lang))));
    }

    // 평점 랭킹 상위 N건을 조회한다 (최소 투표수 이상)
    @GetMapping("/top")
    public ResponseEntity<ApiResponse<List<VideoRankResponse>>> getTopVideos(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) List<String> genre,
            @RequestParam(required = false) Integer yearFrom,
            @RequestParam(required = false) Integer yearTo,
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(defaultValue = "100") int minVoteCount,
            @RequestParam(required = false) Boolean hasOst,
            @RequestParam(required = false) List<String> excludeGenres,
            @RequestParam(required = false) String lang
    ) {
        List<String> excluded = excludeGenres == null ? TOP_DEFAULT_EXCLUDED_GENRES : excludeGenres;
        VideoListFilter filter = new VideoListFilter(VideoRequestParams.type(type), genre, yearFrom, yearTo, minVoteCount, hasOst,
                excluded);
        return ResponseEntity.ok(ApiResponse.ok(
                videoService.getTopVideos(filter, clampSize(limit, "limit"), VideoRequestParams.language(lang))));
    }

    // 비디오 단건을 조회해 공통 응답 포맷으로 감싸 반환한다
    @GetMapping("/{contentId}")
    public ResponseEntity<ApiResponse<VideoResponse>> getVideo(
            @PathVariable Integer contentId,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(videoService.getVideo(contentId, VideoRequestParams.language(lang))));
    }

    // 연관 작품 전체를 관련도 순으로 페이지 조회한다 (상세에는 상위 12개만 나간다)
    @GetMapping("/{contentId}/related")
    public ResponseEntity<ApiResponse<Page<RelatedContentResponse>>> getRelatedVideos(
            @PathVariable Integer contentId,
            @RequestParam(required = false) String lang,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int pageSize = clampSize(size, "size");
        validatePage(page, pageSize);
        return ResponseEntity.ok(ApiResponse.ok(videoService.getRelatedVideos(
                contentId, VideoRequestParams.language(lang), PageRequest.of(page, pageSize))));
    }

    // 영상의 OST 곡 전체를 발매일 순으로 페이지 조회한다 (상세에는 최대 50곡만 나간다)
    @GetMapping("/{contentId}/osts")
    public ResponseEntity<ApiResponse<Page<OstResponse>>> getVideoOsts(
            @PathVariable Integer contentId,
            @RequestParam(required = false) String lang,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int pageSize = clampSize(size, "size");
        validatePage(page, pageSize);
        return ResponseEntity.ok(ApiResponse.ok(videoService.getVideoOsts(
                contentId, PageRequest.of(page, pageSize), VideoRequestParams.language(lang))));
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

    // size·limit 이 1 미만이면 400, 50 을 넘으면 50 으로 맞춘다 (page 음수와 같은 규칙)
    private int clampSize(int size, String name) {
        if (size < 1) {
            throw new IllegalArgumentException(name + " 는 1 이상이어야 합니다");
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    // 허용된 정렬 필드만 받고, 그 외에는 기본값으로 대체한다 (모두 내림차순)
}
