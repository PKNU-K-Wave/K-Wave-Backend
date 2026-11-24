package com.init.kwave.song.repository;

// 카테고리 추천 점수 계산에 필요한 곡 컬럼만 담는다.
// 곡 1만4천여 건을 엔티티로 읽으면 행마다 아티스트 전체 컬럼(소개글 등)까지 같이 받아 요청 1번에 약 19MB 가 오가서 필요한 값만 읽는다
public record SongRecommendationRow(
        Integer songId,
        String title,
        String featuring,
        Integer artistId,
        String artistName,
        Boolean isGroup
) {
}
