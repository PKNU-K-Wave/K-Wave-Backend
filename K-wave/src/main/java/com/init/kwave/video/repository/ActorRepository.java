package com.init.kwave.video.repository;

import com.init.kwave.video.entity.Actor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ActorRepository extends JpaRepository<Actor, Integer> {

    @Query("""
            SELECT a FROM Actor a
            WHERE a.actorId IN (
                SELECT va.actorId FROM VideoActor va WHERE va.contentId = :contentId
            )
            """)
    List<Actor> findAllByContentId(@Param("contentId") Integer contentId);

    Optional<Actor> findByTmdbPersonId(Long tmdbPersonId);
}
