package com.init.kwave.filming.service;

import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.filming.dto.FilmingLocationResponse;
import com.init.kwave.filming.entity.FilmingLocation;
import com.init.kwave.filming.entity.FilmingLocationTranslation;
import com.init.kwave.filming.repository.FilmingLocationRepository;
import com.init.kwave.filming.repository.FilmingLocationTranslationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

// 작품 촬영지 조회. 요청 언어 번역(장소 이름·시·도·장면)을 붙이고, 없으면 한국어로 돌려준다
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FilmingLocationService {

    private final FilmingLocationRepository locationRepository;
    private final FilmingLocationTranslationRepository translationRepository;

    // 영상 상세: 이 작품의 촬영지. 사진 있는 곳 먼저, 그 안에서는 CSV 순서. 없으면 빈 목록
    public List<FilmingLocationResponse> locationsOfVideo(Integer contentId, String language) {
        List<FilmingLocation> locations = locationRepository.findByContentIdOrderBySortOrderAsc(contentId);
        if (locations.isEmpty()) {
            return List.of();
        }
        Map<Integer, FilmingLocationTranslation> translations = SupportedLanguage.KOREAN.equals(language)
                ? Map.of()
                : translationRepository.findByLocationIdInAndLanguage(
                                locations.stream().map(FilmingLocation::getLocationId).toList(), language).stream()
                        .collect(Collectors.toMap(FilmingLocationTranslation::getLocationId, Function.identity()));
        return locations.stream()
                .sorted(Comparator.comparing((FilmingLocation location) -> location.getImageUrl() == null))
                .map(location -> toResponse(location, translations.get(location.getLocationId()), language))
                .toList();
    }

    private static FilmingLocationResponse toResponse(FilmingLocation location, FilmingLocationTranslation translation,
                                                      String language) {
        boolean sceneTranslated = translation != null && translation.getScene() != null;
        String scene = sceneTranslated ? translation.getScene() : location.getScene();
        String sceneLanguage = scene == null ? null : sceneTranslated ? language : SupportedLanguage.KOREAN;
        String name = translation == null ? location.getPlaceName() : translation.getPlaceName();
        String region = translation == null || translation.getRegion() == null
                ? location.getRegion() : translation.getRegion();
        return new FilmingLocationResponse(name, location.getPlaceName(), region, scene, sceneLanguage,
                location.getImageUrl(), location.getMapUrl());
    }
}
