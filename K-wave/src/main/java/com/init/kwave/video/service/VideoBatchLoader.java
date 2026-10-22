package com.init.kwave.video.service;

import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.video.repository.GenreCodeRepository;
import com.init.kwave.video.repository.GenreRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 영상 여러 건의 번역·장르를 한 번에 조회한다 (목록·랭킹·필모그래피·연관 작품이 함께 쓰는 N+1 방지 로더)
@Component
@RequiredArgsConstructor
public class VideoBatchLoader {

    private static final String KOREAN = "ko";
    private static final String DEFAULT_LANGUAGE = "en";

    private final ContentTranslationRepository contentTranslationRepository;
    private final GenreRepository genreRepository;
    private final GenreCodeRepository genreCodeRepository;

    // contentId 별 번역을 요청 언어 우선, 없으면 한국어로 채운다
    public Map<Integer, ContentTranslation> translations(List<Integer> contentIds, String language) {
        if (contentIds.isEmpty()) {
            return Map.of();
        }
        String requested = language == null || language.isBlank() ? DEFAULT_LANGUAGE : language;

        Map<Integer, ContentTranslation> map = new HashMap<>();
        contentTranslationRepository.findByContentIdInAndLanguage(contentIds, KOREAN)
                .forEach(t -> map.put(t.getContentId(), t));
        if (!KOREAN.equals(requested)) {
            contentTranslationRepository.findByContentIdInAndLanguage(contentIds, requested)
                    .forEach(t -> map.put(t.getContentId(), t));
        }
        return map;
    }

    // contentId 별 장르 이름 목록
    public Map<Integer, List<String>> genres(List<Integer> contentIds) {
        if (contentIds.isEmpty()) {
            return Map.of();
        }
        Map<Integer, List<String>> map = new HashMap<>();
        genreRepository.findAllByContentIdIn(contentIds).forEach(row ->
                map.computeIfAbsent(row.getContentId(), key -> new ArrayList<>()).add(row.getGenreName()));
        return map;
    }

    // contentId 별 공통 장르 코드 목록 (프론트가 /videos/genres 의 이름과 맞춰 언어별로 표시)
    public Map<Integer, List<String>> genreCodes(List<Integer> contentIds) {
        if (contentIds.isEmpty()) {
            return Map.of();
        }
        Map<Integer, List<String>> map = new HashMap<>();
        genreCodeRepository.findCodesByContentIds(contentIds).forEach(row ->
                map.computeIfAbsent(row.getContentId(), key -> new ArrayList<>()).add(row.getCode()));
        return map;
    }
}
