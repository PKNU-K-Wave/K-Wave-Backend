package com.init.kwave.video.service;

import com.init.kwave.common.util.ImageUrls;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.video.dto.RelatedContentResponse;
import com.init.kwave.video.dto.SharedActorResponse;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.RelatedVideoRow;
import com.init.kwave.video.repository.SharedActorRow;
import com.init.kwave.video.repository.VideoActorRepository;
import com.init.kwave.video.repository.VideoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

// 같은 배우가 나온 연관 작품을 관련도 순으로 고르고, 함께 나온 배우를 연결 이유로 붙인다
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RelatedVideoService {

    private static final String RELATION_TYPE = "CO_STAR";
    // 평점이 같은 관련도일 때 투표 수가 이보다 적은 작품은 뒤로 보낸다 (목록 평점순과 같은 기준)
    private static final int VOTE_FLOOR = 30;

    private final VideoActorRepository videoActorRepository;
    private final VideoRepository videoRepository;
    private final VideoBatchLoader videoBatchLoader;
    private final ActorNameLoader actorNameLoader;

    // 기준 영상의 연관 작품을 한 페이지 조회한다 (함께 나온 배우 수 → 평점 순)
    public Page<RelatedContentResponse> getRelated(Integer contentId, String language, Pageable pageable) {
        Page<RelatedVideoRow> rows = videoActorRepository.findRelatedVideos(contentId, VOTE_FLOOR, pageable);
        List<Integer> relatedIds = rows.getContent().stream().map(RelatedVideoRow::getContentId).toList();
        if (relatedIds.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, rows.getTotalElements());
        }
        Map<Integer, Video> videos = videoRepository.findByContentIdIn(relatedIds).stream()
                .collect(Collectors.toMap(Video::getContentId, Function.identity()));
        Map<Integer, ContentTranslation> translations = videoBatchLoader.translations(relatedIds, language);
        Map<Integer, List<SharedActorResponse>> sharedActors = loadSharedActors(contentId, relatedIds, language);

        List<RelatedContentResponse> content = new ArrayList<>();
        for (Integer relatedId : relatedIds) {
            Video video = videos.get(relatedId);
            if (video != null) {
                content.add(toResponse(video, translations.get(relatedId), sharedActors.getOrDefault(relatedId, List.of())));
            }
        }
        return new PageImpl<>(content, pageable, rows.getTotalElements());
    }

    // 연관 작품별 공통 출연 배우. 이름은 요청 언어(없으면 원문)
    private Map<Integer, List<SharedActorResponse>> loadSharedActors(Integer contentId, List<Integer> relatedIds,
                                                                     String language) {
        List<SharedActorRow> rows = videoActorRepository.findSharedActors(contentId, relatedIds);
        Map<Integer, String> names = actorNameLoader.names(rows.stream().map(SharedActorRow::getActorId).toList(), language);
        Map<Integer, List<SharedActorResponse>> map = new HashMap<>();
        for (SharedActorRow row : rows) {
            map.computeIfAbsent(row.getContentId(), key -> new ArrayList<>())
                    .add(new SharedActorResponse(row.getActorId(), names.getOrDefault(row.getActorId(), row.getName()),
                            row.getName()));
        }
        return map;
    }

    private RelatedContentResponse toResponse(Video video, ContentTranslation translation,
                                              List<SharedActorResponse> sharedActors) {
        return new RelatedContentResponse(
                video.getContentId(),
                video.getContent().getSubcategory().getCode(),
                translation == null ? video.getTitle() : translation.getTitle(),
                video.getPosterUrl(),
                ImageUrls.posterThumb(video.getPosterUrl()),
                RELATION_TYPE,
                sharedActors
        );
    }
}
