package com.init.kwave.video.repository;

import com.init.kwave.video.entity.Actor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ActorRepository extends JpaRepository<Actor, Integer> {

    // 영상의 출연진을 출연 순서(주연 먼저)대로 조회한다. 순서를 모르는 배우는 뒤로 보낸다
    @Query("""
            SELECT a FROM Actor a
            JOIN VideoActor va ON va.actorId = a.actorId
            WHERE va.contentId = :contentId
            ORDER BY CASE WHEN va.castOrder IS NULL THEN 1 ELSE 0 END, va.castOrder, a.actorId
            """)
    List<Actor> findAllByContentId(@Param("contentId") Integer contentId);

    Optional<Actor> findByTmdbPersonId(Long tmdbPersonId);
}
