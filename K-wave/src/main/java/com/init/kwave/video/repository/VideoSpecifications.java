package com.init.kwave.video.repository;

import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.video.entity.Video;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.Collection;

// 영상 목록 조회 조건을 필요한 것만 골라 조합할 수 있게 하는 Specification 모음
public final class VideoSpecifications {

    private VideoSpecifications() {
    }

    // 조건 없음(전체). 다른 조건을 and 로 이어 붙이는 시작점
    public static Specification<Video> all() {
        return (root, query, cb) -> cb.conjunction();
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

    // 주어진 contentId 목록에 속하지 않는 영상
    public static Specification<Video> notInContentIds(Collection<Integer> contentIds) {
        return (root, query, cb) -> cb.not(root.get("contentId").in(contentIds));
    }

    // 투표 수가 최소값 이상인 영상
    public static Specification<Video> hasMinVoteCount(int minVoteCount) {
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("voteCount"), minVoteCount);
    }

    // 평점순 정렬. 방향과 관계없이 투표 수가 하한 미만인 작품은 숨기지 않고 뒤로 보낸다 (count 쿼리에는 정렬을 붙이지 않음)
    public static Specification<Video> orderByRatingWithVoteFloor(int voteFloor, boolean ascending) {
        return (root, query, cb) -> {
            if (query != null && !Long.class.equals(query.getResultType())) {
                query.orderBy(
                        cb.desc(cb.selectCase().when(cb.ge(root.get("voteCount"), voteFloor), 1).otherwise(0)),
                        ascending ? cb.asc(root.get("voteAverage")) : cb.desc(root.get("voteAverage")),
                        cb.desc(root.get("voteCount")),
                        cb.asc(root.get("contentId")));
            }
            return cb.conjunction();
        };
    }

    // OST 곡이 하나 이상 연결된 영상
    public static Specification<Video> hasOst() {
        return (root, query, cb) -> {
            Subquery<Integer> ost = query.subquery(Integer.class);
            Root<ContentRelation> relation = ost.from(ContentRelation.class);
            ost.select(relation.get("relationId")).where(
                    cb.equal(relation.get("sourceContentId"), root.get("contentId")),
                    cb.equal(relation.get("relationType"), "OST_OF"));
            return cb.exists(ost);
        };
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
