package com.init.kwave.video.repository;

import com.init.kwave.video.entity.VideoActor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface VideoActorRepository extends JpaRepository<VideoActor, VideoActor.PK> {

    List<VideoActor> findByContentId(Integer contentId);

    // 배우의 출연작 수
    long countByActorId(Integer actorId);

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
}
