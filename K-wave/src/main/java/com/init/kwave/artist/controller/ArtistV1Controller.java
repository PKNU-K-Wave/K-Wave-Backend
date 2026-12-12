package com.init.kwave.artist.controller;

import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.artist.dto.MemberResponse;
import com.init.kwave.artist.dto.SoloGroupResponse;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.song.dto.SongResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
import java.util.Locale;
import java.util.Map;

@RestController
@Tag(name = "아티스트", description = "아티스트와 멤버")
@RequestMapping("/api/v1/artists")
@RequiredArgsConstructor
public class ArtistV1Controller {

    private static final int MAX_PAGE_SIZE = 50;
    private static final long MAX_OFFSET = 10_000;
    private static final int MAX_AGENCY_LENGTH = 100;
    private static final String DEFAULT_SORT = "debutYear";
    // lang 을 안 보내면 영상 API 와 같이 영어로 응답한다
    private static final String DEFAULT_LANGUAGE = "en";
    // 대소문자를 무시하고 받은 정렬 이름을 실제 필드 이름으로 바꾼다
    private static final Map<String, String> SORTS = Map.of(
            "debutyear", "debutYear",
            "tracktotal", "trackTotal",
            "name", "name",
            "popularity", "lastfmListeners");

    private final ArtistService artistService;

    @GetMapping
    public ResponseEntity<ApiResponse<Page<ArtistResponse>>> getArtists(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String direction,
            @RequestParam(required = false) String generation,
            @RequestParam(required = false) String agency,
            @RequestParam(required = false) String lang
    ) {
        int pageSize = clampSize(size);
        validatePage(page, pageSize);
        Pageable pageable = PageRequest.of(page, pageSize, sort(sort, direction));
        return ResponseEntity.ok(ApiResponse.ok(artistService.getArtists(
                pageable, generation(generation), agency(agency), SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
    }

    @GetMapping("/filters")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getFilters() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "generation", true, "generations", artistService.getGenerations(), "agency", true)));
    }

    // 소속사 원본 표기 또는 그룹사 이름(HYBE). 비어 있으면 필터 없음, 컬럼 길이(100)를 넘으면 400
    private static String agency(String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim();
        if (normalized.length() > MAX_AGENCY_LENGTH) {
            throw new IllegalArgumentException("agency 는 " + MAX_AGENCY_LENGTH + "자 이하여야 합니다");
        }
        return normalized;
    }

    private static String generation(String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim();
        if (normalized.length() > 10 || !normalized.matches("[1-9][0-9]?([.][0-9])?세대")) {
            throw new IllegalArgumentException("generation must be a stored generation code, for example 4세대");
        }
        return normalized;
    }

    @GetMapping("/{artistId}")
    public ResponseEntity<ApiResponse<ArtistResponse>> getArtist(
            @PathVariable Integer artistId,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(artistService.getArtist(artistId, SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
    }

    @GetMapping("/{artistId}/members")
    public ResponseEntity<ApiResponse<List<MemberResponse>>> getMembers(
            @PathVariable Integer artistId,
            @RequestParam(required = false) String lang,
            @RequestParam(defaultValue = "true") boolean includeFormer
    ) {
        return ResponseEntity.ok(ApiResponse.ok(artistService.getMembers(
                artistId, SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE), includeFormer)));
    }

    // 솔로 아티스트의 원래 그룹 (그룹이 여러 개면 모두, 없으면 빈 목록)
    @GetMapping("/{artistId}/groups")
    public ResponseEntity<ApiResponse<List<SoloGroupResponse>>> getSoloGroups(
            @PathVariable Integer artistId,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(artistService.getSoloGroups(
                artistId, SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
    }

    // 같은 소속사 아티스트 (같은 레이블 먼저, 이어서 같은 그룹사 계열)
    @GetMapping("/{artistId}/same-agency")
    public ResponseEntity<ApiResponse<List<ArtistResponse>>> getSameAgencyArtists(
            @PathVariable Integer artistId,
            @RequestParam(defaultValue = "10") int limit,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(artistService.getSameAgencyArtists(
                artistId, clampSize(limit), SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
    }

    @GetMapping("/{artistId}/songs")
    public ResponseEntity<ApiResponse<List<SongResponse>>> getSongs(
            @PathVariable Integer artistId,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(artistService.getSongs(artistId, SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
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

    // size 가 1 미만이면 400, 50 을 넘으면 50 으로 맞춘다
    private int clampSize(int size) {
        if (size < 1) {
            throw new IllegalArgumentException("size 는 1 이상이어야 합니다");
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    // sort·direction 으로 정렬을 만든다. 같은 값끼리는 artistId 로 순서를 고정한다
    private static Sort sort(String sort, String direction) {
        String key = sort == null || sort.isBlank() ? DEFAULT_SORT : sort.trim();
        String property = SORTS.get(key.toLowerCase(Locale.ROOT));
        if (property == null) {
            throw new IllegalArgumentException("sort 는 debutYear, trackTotal, name, popularity 중 하나여야 합니다: " + sort);
        }
        return Sort.by(direction(direction), property).and(Sort.by("artistId"));
    }

    private static Sort.Direction direction(String direction) {
        if (direction == null || direction.isBlank()) {
            return Sort.Direction.DESC;
        }
        return switch (direction.trim().toLowerCase(Locale.ROOT)) {
            case "asc" -> Sort.Direction.ASC;
            case "desc" -> Sort.Direction.DESC;
            default -> throw new IllegalArgumentException("direction 은 asc 또는 desc 여야 합니다: " + direction);
        };
    }
}
