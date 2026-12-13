package com.init.kwave.video.repository;

import com.init.kwave.video.entity.VideoActor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface VideoActorRepository extends JpaRepository<VideoActor, VideoActor.PK> {

    List<VideoActor> findByContentId(Integer contentId);

    // 배우의 출연작 수
    long countByActorId(Integer actorId);

    // 배우 여러 명의 출연작 수를 한 번에 센다 (출연 행이 없는 배우는 결과에 없다)
    @Query("""
            SELECT va.actorId AS actorId, COUNT(va) AS filmographyCount
            FROM VideoActor va
            WHERE va.actorId IN :actorIds
            GROUP BY va.actorId
            """)
    List<ActorFilmographyCountRow> countByActorIds(@Param("actorIds") Collection<Integer> actorIds);

    // 배우의 출연작 목록 (배역명 포함)
    List<VideoActor> findByActorId(Integer actorId);

    // 아직 순서가 없는 출연 행에만 출연 순서를 채운다 (이미 있으면 건드리지 않음). 바뀐 행 수를 돌려준다
    @Modifying
    @Query("""
            UPDATE VideoActor va SET va.castOrder = :castOrder
            WHERE va.actorId = :actorId AND va.contentId = :contentId AND va.castOrder IS NULL
            """)
    int fillCastOrder(@Param("actorId") Integer actorId, @Param("contentId") Integer contentId,
                      @Param("castOrder") Integer castOrder);

    // 같은 배우가 나온 다른 영상을 함께 나온 배우 수 → 평점(투표 하한 이상 먼저) 순으로 조회한다
    @Query(value = """
            SELECT va2.content_id AS contentId, COUNT(*) AS sharedCount
            FROM video_actor va1
            JOIN video_actor va2 ON va2.actor_id = va1.actor_id AND va2.content_id <> va1.content_id
            JOIN video v ON v.content_id = va2.content_id
            WHERE va1.content_id = :contentId
            GROUP BY va2.content_id, v.vote_count, v.vote_average
            ORDER BY sharedCount DESC, (v.vote_count >= :voteFloor) DESC, v.vote_average DESC, v.vote_count DESC, va2.content_id
            """,
            countQuery = """
            SELECT COUNT(DISTINCT va2.content_id)
            FROM video_actor va1
            JOIN video_actor va2 ON va2.actor_id = va1.actor_id AND va2.content_id <> va1.content_id
            WHERE va1.content_id = :contentId
            """,
            nativeQuery = true)
    Page<RelatedVideoRow> findRelatedVideos(@Param("contentId") Integer contentId,
                                            @Param("voteFloor") int voteFloor, Pageable pageable);

    // 기준 작품과 주어진 연관 작품들에 함께 나온 배우를 기준 작품의 출연 순서대로 조회한다
    @Query(value = """
            SELECT va2.content_id AS contentId, a.actor_id AS actorId, a.name AS name
            FROM video_actor va1
            JOIN video_actor va2 ON va2.actor_id = va1.actor_id AND va2.content_id <> va1.content_id
            JOIN actor a ON a.actor_id = va1.actor_id
            WHERE va1.content_id = :contentId AND va2.content_id IN (:relatedIds)
            ORDER BY va1.cast_order IS NULL, va1.cast_order, a.actor_id
            """, nativeQuery = true)
    List<SharedActorRow> findSharedActors(@Param("contentId") Integer contentId,
                                          @Param("relatedIds") List<Integer> relatedIds);
}
