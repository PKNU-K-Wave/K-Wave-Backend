package com.init.kwave.video.service;

import com.init.kwave.video.dto.ActorResponse;
import com.init.kwave.video.dto.FamousLineResponse;
import com.init.kwave.video.dto.VideoResponse;
import com.init.kwave.video.entity.Actor;
import com.init.kwave.video.entity.FamousLine;
import com.init.kwave.video.entity.FamousLineTranslation;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.FamousLineRepository;
import com.init.kwave.video.repository.FamousLineTranslationRepository;
import com.init.kwave.video.repository.VideoRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VideoService {

    private final VideoRepository videoRepository;
    private final ActorRepository actorRepository;
    private final FamousLineRepository famousLineRepository;
    private final FamousLineTranslationRepository famousLineTranslationRepository;

    public VideoResponse getVideo(Integer contentId, String language) {
        log.debug("비디오 조회 요청: contentId={}, language={}", contentId, language);

        Video video = videoRepository.findById(contentId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Video not found: " + contentId));

        List<ActorResponse> actors = actorRepository.findAllByContentId(contentId)
                .stream()
                .map(this::toActorResponse)
                .toList();

        List<FamousLineResponse> famousLines = loadFamousLines(contentId, language);

        return new VideoResponse(
                video.getContentId(),
                video.getType(),
                video.getTitle(),
                video.getGenre(),
                video.getReleaseDate(),
                video.getDirector(),
                video.getPosterUrl(),
                actors,
                famousLines
        );
    }

    private List<FamousLineResponse> loadFamousLines(Integer contentId, String language) {
        List<FamousLine> lines = famousLineRepository.findByContentId(contentId);
        if (lines.isEmpty()) {
            return List.of();
        }

        List<Integer> lineIds = lines.stream().map(FamousLine::getLineId).toList();
        Map<Integer, String> translationMap = famousLineTranslationRepository
                .findByLineIdInAndLanguage(lineIds, language)
                .stream()
                .collect(Collectors.toMap(
                        FamousLineTranslation::getLineId,
                        FamousLineTranslation::getLineText,
                        (a, b) -> a
                ));

        return lines.stream()
                .map(line -> new FamousLineResponse(
                        line.getLineId(),
                        translationMap.getOrDefault(line.getLineId(), line.getLineText())
                ))
                .toList();
    }

    private ActorResponse toActorResponse(Actor actor) {
        return new ActorResponse(actor.getActorId(), actor.getName(), actor.getProfileUrl());
    }
}
