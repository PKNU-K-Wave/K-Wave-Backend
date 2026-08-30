package com.init.kwave.video.service;

import com.init.kwave.video.dto.ActorProfileResponse;
import com.init.kwave.video.entity.Actor;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.VideoActorRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ActorService {

    private final ActorRepository actorRepository;
    private final VideoActorRepository videoActorRepository;

    // 배우 프로필과 출연작 수를 조회한다
    public ActorProfileResponse getActorProfile(Integer actorId) {
        Actor actor = actorRepository.findById(actorId)
                .orElseThrow(() -> new EntityNotFoundException("Actor not found: " + actorId));

        long filmographyCount = videoActorRepository.countByActorId(actorId);

        return new ActorProfileResponse(
                actor.getActorId(),
                actor.getName(),
                actor.getProfileUrl(),
                actor.getTmdbPersonId(),
                filmographyCount
        );
    }
}
