package com.init.kwave.video.dto;

import java.util.List;

// 영상 목록의 필터 조건 (비어 있는 조건은 적용하지 않는다). genres 는 공통 코드나 원본 장르 이름이며 하나라도 맞으면 포함한다
// excludeGenres 는 하나라도 가진 영상을 뺀다 (예: 랭킹에서 콘서트·다큐 필름 제외)
public record VideoListFilter(String type, List<String> genres, Integer yearFrom, Integer yearTo, Integer minVoteCount,
                              Boolean hasOst, List<String> excludeGenres) {

    private static final int MIN_YEAR = 1900;
    private static final int MAX_YEAR = 2100;

    public VideoListFilter {
        genres = cleanGenres(genres);
        excludeGenres = cleanGenres(excludeGenres);
        validateYear(yearFrom, "yearFrom");
        validateYear(yearTo, "yearTo");
        if (minVoteCount != null && minVoteCount < 0) {
            throw new IllegalArgumentException("minVoteCount 는 0 이상이어야 합니다");
        }
        if (yearFrom != null && yearTo != null && yearFrom > yearTo) {
            throw new IllegalArgumentException("yearFrom 은 yearTo 보다 클 수 없습니다");
        }
    }

    // 빈 값을 빼고 앞뒤 공백을 지운 장르 목록
    private static List<String> cleanGenres(List<String> values) {
        return values == null ? List.of()
                : values.stream().filter(g -> g != null && !g.isBlank()).map(String::trim).toList();
    }

    private static void validateYear(Integer year, String name) {
        if (year != null && (year < MIN_YEAR || year > MAX_YEAR)) {
            throw new IllegalArgumentException(name + " 는 " + MIN_YEAR + "~" + MAX_YEAR + " 사이여야 합니다");
        }
    }
}
