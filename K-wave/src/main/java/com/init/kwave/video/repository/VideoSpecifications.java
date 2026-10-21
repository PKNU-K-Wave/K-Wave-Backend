package com.init.kwave.video.repository;

import com.init.kwave.video.entity.Video;
import org.springframework.data.jpa.domain.Specification;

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
}
