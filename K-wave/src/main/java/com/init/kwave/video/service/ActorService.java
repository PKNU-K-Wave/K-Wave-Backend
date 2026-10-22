package com.init.kwave.video.service;

import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.video.dto.ActorProfileResponse;
import com.init.kwave.video.dto.FilmographyItemResponse;
import com.init.kwave.video.entity.Actor;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.entity.VideoActor;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.VideoActorRepository;
import com.init.kwave.video.repository.VideoRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ActorService {

    private final ActorRepository actorRepository;
    private final VideoActorRepository videoActorRepository;
    private final VideoRepository videoRepository;
    private final ContentTranslationRepository contentTranslationRepository;

    // 배우 프로필과 출연작 수를 조회한다
    public ActorProfileResponse getActorProfile(Integer actorId) {
        Actor actor = findActorOrThrow(actorId);
        long filmographyCount = videoActorRepository.countByActorId(actorId);

        return new ActorProfileResponse(
                actor.getActorId(),
                actor.getName(),
                actor.getProfileUrl(),
                ImageUrls.profileThumb(actor.getProfileUrl()),
                actor.getTmdbPersonId(),
                filmographyCount
        );
    }

    // 배우의 출연작 목록을 개봉일 내림차순으로 조회한다 (배역명 포함)
    public List<FilmographyItemResponse> getFilmography(Integer actorId, String language) {
        findActorOrThrow(actorId);

        List<VideoActor> links = videoActorRepository.findByActorId(actorId);
        if (links.isEmpty()) {
            return List.of();
        }

        Map<Integer, String> characterMap = new HashMap<>();
        links.forEach(link -> characterMap.put(link.getContentId(), link.getCharacterName()));

        List<Integer> contentIds = links.stream().map(VideoActor::getContentId).toList();
        Map<Integer, ContentTranslation> translationMap = loadTranslations(contentIds, language);

        return videoRepository.findByContentIdIn(contentIds).stream()
                .map(video -> toFilmographyItem(video, characterMap, translationMap))
                .sorted(Comparator.comparing(
                        FilmographyItemResponse::releaseDate,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private FilmographyItemResponse toFilmographyItem(
            Video video,
            Map<Integer, String> characterMap,
            Map<Integer, ContentTranslation> translationMap) {
        Integer contentId = video.getContentId();
        ContentTranslation translation = translationMap.get(contentId);

        return new FilmographyItemResponse(
                contentId,
                translation == null ? video.getTitle() : translation.getTitle(),
                video.getPosterUrl(),
                ImageUrls.posterThumb(video.getPosterUrl()),
                video.getReleaseDate(),
                video.getContent().getSubcategory().getCode(),
                characterMap.get(contentId),
                video.getVoteAverage()
        );
    }

    // 요청 언어 우선, 없으면 ko 로 폴백하는 번역을 한 번에 조회한다
    private Map<Integer, ContentTranslation> loadTranslations(List<Integer> contentIds, String language) {
        String requested = language == null || language.isBlank() ? "en" : language;

        Map<Integer, ContentTranslation> map = new HashMap<>();
        contentTranslationRepository.findByContentIdInAndLanguage(contentIds, "ko")
                .forEach(t -> map.put(t.getContentId(), t));
        if (!"ko".equals(requested)) {
            contentTranslationRepository.findByContentIdInAndLanguage(contentIds, requested)
                    .forEach(t -> map.put(t.getContentId(), t));
        }
        return map;
    }

    private Actor findActorOrThrow(Integer actorId) {
        return actorRepository.findById(actorId)
                .orElseThrow(() -> new EntityNotFoundException("Actor not found: " + actorId));
    }
}
