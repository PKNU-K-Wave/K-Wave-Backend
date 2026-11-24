package com.init.kwave.video.repository;

import com.init.kwave.video.entity.ActorTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ActorTranslationRepository extends JpaRepository<ActorTranslation, ActorTranslation.Key> {

    List<ActorTranslation> findByActorIdInAndLanguage(Collection<Integer> actorIds, String language);
}
