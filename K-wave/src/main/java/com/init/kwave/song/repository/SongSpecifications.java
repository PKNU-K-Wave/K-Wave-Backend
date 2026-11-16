package com.init.kwave.song.repository;

import com.init.kwave.song.entity.Song;
import jakarta.persistence.criteria.Path;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;

// 곡 목록 조회 조건을 필요한 것만 골라 조합할 수 있게 하는 Specification 모음
public final class SongSpecifications {

    private SongSpecifications() {
    }

    // 조건 없음(전체). 다른 조건을 and 로 이어 붙이는 시작점
    public static Specification<Song> all() {
        return (root, query, cb) -> cb.conjunction();
    }

    // 대표 장르(genre_main)가 같은 곡
    public static Specification<Song> hasGenreMain(String genreMain) {
        return (root, query, cb) -> cb.equal(root.get("genreMain"), genreMain);
    }

    // 그해(1월 1일 ~ 12월 31일) 발매된 곡
    public static Specification<Song> releasedInYear(int year) {
        return (root, query, cb) -> cb.between(root.get("releaseDate"), LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
    }

    // 대표 분위기(mood_main)가 같은 곡
    public static Specification<Song> hasMoodMain(String moodMain) {
        return (root, query, cb) -> cb.equal(root.get("moodMain"), moodMain);
    }

    // 인기순 정렬. 방향과 관계없이 Last.fm 청취자 수가 없는 곡은 뒤로 보낸다 (count 쿼리에는 정렬을 붙이지 않음)
    public static Specification<Song> orderByPopularity(boolean ascending) {
        return (root, query, cb) -> {
            if (query != null && !Long.class.equals(query.getResultType())) {
                Path<Integer> listeners = root.get("lastfmListeners");
                query.orderBy(
                        cb.asc(cb.selectCase().when(cb.isNull(listeners), 1).otherwise(0)),
                        ascending ? cb.asc(listeners) : cb.desc(listeners),
                        cb.asc(root.get("songId")));
            }
            return cb.conjunction();
        };
    }
}
