package com.init.kwave.artist.repository;

import com.init.kwave.artist.entity.Artist;
import jakarta.persistence.criteria.Path;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;

// 아티스트 목록 조회 조건을 필요한 것만 골라 조합할 수 있게 하는 Specification 모음
public final class ArtistSpecifications {

    private ArtistSpecifications() {
    }

    // 조건 없음(전체). 다른 조건을 and 로 이어 붙이는 시작점
    public static Specification<Artist> all() {
        return (root, query, cb) -> cb.conjunction();
    }

    public static Specification<Artist> hasGeneration(String generation) {
        return (root, query, cb) -> cb.equal(cb.trim(root.get("generation")), generation);
    }

    // 소속사 원본 표기 중 하나와 일치 (앞뒤 공백 무시)
    public static Specification<Artist> hasAgencyIn(Collection<String> agencies) {
        return (root, query, cb) -> cb.trim(root.get("agency")).in(agencies);
    }

    // 특정 아티스트 제외
    public static Specification<Artist> notArtist(Integer artistId) {
        return (root, query, cb) -> cb.notEqual(root.get("artistId"), artistId);
    }

    // 그해 데뷔한 아티스트
    public static Specification<Artist> debutedIn(int year) {
        return (root, query, cb) -> cb.equal(root.get("debutYear"), year);
    }

    // 인기순 정렬. 방향과 관계없이 Last.fm 청취자 수가 없는 아티스트는 뒤로 보낸다 (count 쿼리에는 정렬을 붙이지 않음)
    public static Specification<Artist> orderByPopularity(boolean ascending) {
        return (root, query, cb) -> {
            if (query != null && !Long.class.equals(query.getResultType())) {
                Path<Integer> listeners = root.get("lastfmListeners");
                query.orderBy(
                        cb.asc(cb.selectCase().when(cb.isNull(listeners), 1).otherwise(0)),
                        ascending ? cb.asc(listeners) : cb.desc(listeners),
                        cb.asc(root.get("artistId")));
            }
            return cb.conjunction();
        };
    }
}
