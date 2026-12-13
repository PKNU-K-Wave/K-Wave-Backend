package com.init.kwave.song.repository;

import com.init.kwave.song.entity.Song;
import com.init.kwave.content.entity.ContentRelation;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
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

    // Use the same video -> song OST_OF relation as VideoOstRepository; EXISTS avoids duplicate songs.
    public static Specification<Song> isOst() {
        return (root, query, cb) -> {
            Subquery<Integer> ost = query.subquery(Integer.class);
            Root<ContentRelation> relation = ost.from(ContentRelation.class);
            ost.select(cb.literal(1)).where(
                    cb.equal(relation.get("targetContentId"), root.get("content").get("contentId")),
                    cb.equal(relation.get("relationType"), "OST_OF"));
            return cb.exists(ost);
        };
    }

    // 대표 장르(genre_main)가 같은 곡
    public static Specification<Song> hasGenreMain(String genreMain) {
        return (root, query, cb) -> cb.equal(root.get("genreMain"), genreMain);
    }

    public static Specification<Song> hasMoodMain(String moodMain) {
        return (root, query, cb) -> cb.equal(root.get("moodMain"), moodMain);
    }

    // 그해(1월 1일 ~ 12월 31일) 발매된 곡
    public static Specification<Song> releasedInYear(int year) {
        return (root, query, cb) -> cb.between(root.get("releaseDate"), LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
    }

    // 발매 연도 범위 (양 끝 포함). 한쪽이 null 이면 그쪽은 열어 둔다
    public static Specification<Song> releasedBetweenYears(Integer fromYear, Integer toYear) {
        return (root, query, cb) -> {
            if (fromYear != null && toYear != null) {
                return cb.between(root.get("releaseDate"), LocalDate.of(fromYear, 1, 1), LocalDate.of(toYear, 12, 31));
            }
            if (fromYear != null) {
                return cb.greaterThanOrEqualTo(root.get("releaseDate"), LocalDate.of(fromYear, 1, 1));
            }
            if (toYear != null) {
                return cb.lessThanOrEqualTo(root.get("releaseDate"), LocalDate.of(toYear, 12, 31));
            }
            return cb.conjunction();
        };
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
