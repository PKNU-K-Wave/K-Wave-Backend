package com.init.kwave.video.dto;

// 장르 필터 칩 하나: 공통 코드, 요청 언어 이름, 해당 영상 수
public record GenreResponse(
        String code,
        String name,
        long count
) {
}
