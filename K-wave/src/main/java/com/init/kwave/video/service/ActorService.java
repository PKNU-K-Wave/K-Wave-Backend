package com.init.kwave.video.service;

import com.init.kwave.common.util.ImageUrls;
import com.init.kwave.content.entity.ContentTranslation;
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
    private final VideoBatchLoader videoBatchLoader;
    private final ActorNameLoader actorNameLoader;
    private final CharacterNameLoader characterNameLoader;

    // 배우 프로필과 출연작 수를 조회한다. 이름은 요청 언어(없으면 원문)
    public ActorProfileResponse getActorProfile(Integer actorId, String language) {
        Actor actor = findActorOrThrow(actorId);
        long filmographyCount = videoActorRepository.countByActorId(actorId);
        String name = actorNameLoader.names(List.of(actorId), language).getOrDefault(actorId, actor.getName());

        return new ActorProfileResponse(
                actor.getActorId(),
                name,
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
        Map<Integer, ContentTranslation> translationMap = videoBatchLoader.translations(contentIds, language);
        Map<Integer, List<String>> genreMap = videoBatchLoader.genres(contentIds, language);
        Map<Integer, List<String>> genreCodeMap = videoBatchLoader.genreCodes(contentIds);
        Map<String, String> characterNames = characterNameLoader.names(characterMap.values(), language);

        return videoRepository.findByContentIdIn(contentIds).stream()
                .map(video -> toFilmographyItem(video, characterMap, characterNames, translationMap, genreMap, genreCodeMap))
                .sorted(Comparator.comparing(
                        FilmographyItemResponse::releaseDate,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private FilmographyItemResponse toFilmographyItem(
            Video video,
            Map<Integer, String> characterMap,
            Map<String, String> characterNames,
            Map<Integer, ContentTranslation> translationMap,
            Map<Integer, List<String>> genreMap,
            Map<Integer, List<String>> genreCodeMap) {
        Integer contentId = video.getContentId();
        ContentTranslation translation = translationMap.get(contentId);
        String character = characterMap.get(contentId);

        return new FilmographyItemResponse(
                contentId,
                translation == null ? video.getTitle() : translation.getTitle(),
                video.getPosterUrl(),
                ImageUrls.posterThumb(video.getPosterUrl()),
                video.getReleaseDate(),
                video.getContent().getSubcategory().getCode(),
                character == null ? null : characterNames.getOrDefault(character, character),
                character,
                video.getVoteAverage(),
                video.getVoteCount(),
                genreMap.getOrDefault(contentId, List.of()),
                genreCodeMap.getOrDefault(contentId, List.of()),
                translation == null ? null : translation.getLanguage()
        );
    }

    private Actor findActorOrThrow(Integer actorId) {
        return actorRepository.findById(actorId)
                .orElseThrow(() -> new EntityNotFoundException("Actor not found: " + actorId));
    }
}
