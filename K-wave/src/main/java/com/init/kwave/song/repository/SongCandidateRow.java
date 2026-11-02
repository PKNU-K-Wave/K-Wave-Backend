package com.init.kwave.song.repository;

import java.time.LocalDate;
import java.util.Map;

// 개인화 추천 후보 계산에 필요한 곡 컬럼만 담는다 (곡 1만 5천 건을 엔티티로 다 올리지 않으려고)
public record SongCandidateRow(
        Integer contentId,
        Integer artistId,
        String genreMain,
        Map<String, Double> genreScores,
        LocalDate releaseDate,
        Boolean isTitleTrack,
        // Last.fm 청취자 수 (못 찾으면 null)
        Integer lastfmListeners
) {
}
