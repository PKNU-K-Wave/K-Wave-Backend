package com.init.kwave.song.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.song.dto.SongOstConnectionsResponse;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.service.SongService;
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

import java.util.Locale;
import java.util.Map;

@RestController
@Tag(name = "곡", description = "K-Pop · OST 곡")
@RequestMapping("/api/v1/songs")
@RequiredArgsConstructor
public class SongV1Controller {

    private static final int MAX_PAGE_SIZE = 50;
    private static final long MAX_OFFSET = 10_000;
    private static final String DEFAULT_SORT = "releaseDate";
    // lang 을 안 보내면 영상 API 와 같이 영어로 응답한다
    private static final String DEFAULT_LANGUAGE = "en";
    // 대소문자를 무시하고 받은 정렬 이름을 실제 필드 이름으로 바꾼다
    private static final Map<String, String> SORTS = Map.of(
            "releasedate", "releaseDate",
            "trackposition", "trackPosition",
            "title", "title",
            "popularity", "lastfmListeners");
    // 대소문자를 무시하고 받은 장르 이름을 genre_main 저장값으로 바꾼다 (k_music_genre.csv 의 대표 장르 7개)
    private static final Map<String, String> GENRES = Map.of(
            "dance", "Dance",
            "ballad", "Ballad",
            "hip-hop", "Hip-Hop",
            "rock", "Rock",
            "r&b", "R&B",
            "indie", "Indie",
            "other", "Other");

    private final SongService songService;
    private static final Map<String, String> MOODS = Map.of(
            "happy", "happy", "sad", "sad", "calm", "calm",
            "romantic", "romantic", "intense", "intense");

    @GetMapping
    public ResponseEntity<ApiResponse<Page<SongResponse>>> getSongs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String direction,
            @RequestParam(required = false) String genre,
            @RequestParam(required = false) String mood,
            @RequestParam(defaultValue = "false") boolean ostOnly,
            @RequestParam(required = false) String lang
    ) {
        int pageSize = clampSize(size);
        validatePage(page, pageSize);
        Pageable pageable = PageRequest.of(page, pageSize, sort(sort, direction));
        return ResponseEntity.ok(ApiResponse.ok(
                songService.getSongs(pageable, genreMain(genre), moodMain(mood), ostOnly, SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
    }

    @GetMapping("/filters")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> getFilters() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of("ostOnly", true)));
    }

    @GetMapping("/{songId}")
    public ResponseEntity<ApiResponse<SongResponse>> getSong(
            @PathVariable Integer songId,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(songService.getSong(songId, SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
    }

    // 곡의 OST 연결: 이 곡이 나온 작품 + 같은 가수의 다른 OST (최대 30개)
    @GetMapping("/{songId}/ost-connections")
    public ResponseEntity<ApiResponse<SongOstConnectionsResponse>> getOstConnections(
            @PathVariable Integer songId,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(songService.getOstConnections(songId, SupportedLanguage.normalize(lang, DEFAULT_LANGUAGE))));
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

    // sort·direction 으로 정렬을 만든다. 같은 값끼리는 songId 로 순서를 고정한다
    private static Sort sort(String sort, String direction) {
        String key = sort == null || sort.isBlank() ? DEFAULT_SORT : sort.trim();
        String property = SORTS.get(key.toLowerCase(Locale.ROOT));
        if (property == null) {
            throw new IllegalArgumentException("sort 는 releaseDate, trackPosition, title, popularity 중 하나여야 합니다: " + sort);
        }
        return Sort.by(direction(direction), property).and(Sort.by("songId"));
    }

    // genre 를 안 보내면 전체(null), 보내면 대표 장르 저장값으로 바꾼다. 모르는 장르는 400
    private static String genreMain(String genre) {
        if (genre == null || genre.isBlank()) {
            return null;
        }
        String genreMain = GENRES.get(genre.trim().toLowerCase(Locale.ROOT));
        if (genreMain == null) {
            throw new IllegalArgumentException("genre 는 Dance, Ballad, Hip-Hop, Rock, R&B, Indie, Other 중 하나여야 합니다: " + genre);
        }
        return genreMain;
    }

    private static String moodMain(String mood) {
        if (mood == null || mood.isBlank()) return null;
        String normalized = MOODS.get(mood.trim().toLowerCase(Locale.ROOT));
        if (normalized == null) throw new IllegalArgumentException("mood must be happy, sad, calm, romantic or intense: " + mood);
        return normalized;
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
