package com.init.kwave.song.repository;

import java.util.Map;

// 비슷한 곡 찾기에 필요한 곡 컬럼만 담는다 (분위기·장르 점수, 같은 곡 판별용 가수·제목)
public record SongScoreRow(
        Integer songId,
        Integer contentId,
        Integer artistId,
        String title,
        Map<String, Double> moodScores,
        Map<String, Double> genreScores
) {
}
