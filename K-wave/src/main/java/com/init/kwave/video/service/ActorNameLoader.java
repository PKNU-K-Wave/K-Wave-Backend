package com.init.kwave.video.service;

import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.video.entity.ActorTranslation;
import com.init.kwave.video.repository.ActorTranslationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

// 배우 여러 명의 요청 언어 이름을 한 번에 모은다 (출연진·공통 출연 배우·프로필이 함께 쓴다)
@Component
@RequiredArgsConstructor
public class ActorNameLoader {

    private final ActorTranslationRepository actorTranslationRepository;

    // actorId 별 요청 언어 이름. 한국어 요청이거나 번역이 없으면 그 배우는 빠진다 (호출하는 쪽이 원문 이름을 쓴다)
    public Map<Integer, String> names(Collection<Integer> actorIds, String language) {
        if (actorIds.isEmpty() || language == null || SupportedLanguage.KOREAN.equals(language)) {
            return Map.of();
        }
        return actorTranslationRepository.findByActorIdInAndLanguage(actorIds.stream().distinct().toList(), language)
                .stream()
                .collect(Collectors.toMap(ActorTranslation::getActorId, ActorTranslation::getName));
    }
}
