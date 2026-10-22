package com.init.kwave.video.repository;

import com.init.kwave.video.entity.Video;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.Collection;

// 영상 목록 조회 조건을 필요한 것만 골라 조합할 수 있게 하는 Specification 모음
public final class VideoSpecifications {

    private VideoSpecifications() {
    }

    // 세부유형(MOVIE/DRAMA) 코드가 같은 영상
    public static Specification<Video> hasType(String subcategoryCode) {
        return (root, query, cb) ->
                cb.equal(root.get("content").get("subcategory").get("code"), subcategoryCode);
    }

    // 주어진 contentId 목록에 속하는 영상
    public static Specification<Video> inContentIds(Collection<Integer> contentIds) {
        return (root, query, cb) -> root.get("contentId").in(contentIds);
    }

    // 개봉일이 해당 연도 1월 1일 이후인 영상
    public static Specification<Video> releasedFromYear(int year) {
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("releaseDate"), LocalDate.of(year, 1, 1));
    }

    // 개봉일이 해당 연도 12월 31일 이전인 영상
    public static Specification<Video> releasedUntilYear(int year) {
        return (root, query, cb) -> cb.lessThanOrEqualTo(root.get("releaseDate"), LocalDate.of(year, 12, 31));
    }
}
