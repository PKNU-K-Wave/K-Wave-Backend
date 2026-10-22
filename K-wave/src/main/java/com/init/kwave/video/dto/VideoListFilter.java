package com.init.kwave.video.dto;

import java.util.List;

// 영상 목록의 필터 조건 (비어 있는 조건은 적용하지 않는다). genres 는 공통 코드나 원본 장르 이름이며 하나라도 맞으면 포함한다
public record VideoListFilter(String type, List<String> genres, Integer yearFrom, Integer yearTo, Integer minVoteCount,
                              Boolean hasOst) {

    private static final int MIN_YEAR = 1900;
    private static final int MAX_YEAR = 2100;

    public VideoListFilter {
        genres = genres == null ? List.of()
                : genres.stream().filter(g -> g != null && !g.isBlank()).map(String::trim).toList();
        validateYear(yearFrom, "yearFrom");
        validateYear(yearTo, "yearTo");
        if (minVoteCount != null && minVoteCount < 0) {
            throw new IllegalArgumentException("minVoteCount 는 0 이상이어야 합니다");
        }
        if (yearFrom != null && yearTo != null && yearFrom > yearTo) {
            throw new IllegalArgumentException("yearFrom 은 yearTo 보다 클 수 없습니다");
        }
    }

    private static void validateYear(Integer year, String name) {
        if (year != null && (year < MIN_YEAR || year > MAX_YEAR)) {
            throw new IllegalArgumentException(name + " 는 " + MIN_YEAR + "~" + MAX_YEAR + " 사이여야 합니다");
        }
    }
}
