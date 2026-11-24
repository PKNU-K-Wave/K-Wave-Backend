package com.init.kwave.video.service;

import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.video.entity.DirectorTranslation;
import com.init.kwave.video.repository.DirectorTranslationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

// 감독 여러 명의 요청 언어 이름을 TMDB 인물 ID 로 한 번에 모은다 (영상 목록·상세가 함께 쓴다)
@Component
@RequiredArgsConstructor
public class DirectorNameLoader {

    private final DirectorTranslationRepository directorTranslationRepository;

    // TMDB 인물 ID 별 요청 언어 이름. 한국어 요청이거나 번역이 없으면 빠진다 (호출하는 쪽이 원문 감독 이름을 쓴다)
    public Map<Long, String> names(Collection<Long> tmdbPersonIds, String language) {
        if (language == null || SupportedLanguage.KOREAN.equals(language)) {
            return Map.of();
        }
        List<Long> ids = tmdbPersonIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return directorTranslationRepository.findByTmdbPersonIdInAndLanguage(ids, language).stream()
                .collect(Collectors.toMap(DirectorTranslation::getTmdbPersonId, DirectorTranslation::getName));
    }

    // 원문 감독 이름 대신 보여 줄 이름 (번역이 없으면 원문)
    public static String nameOf(Map<Long, String> names, Long tmdbPersonId, String original) {
        String translated = tmdbPersonId == null ? null : names.get(tmdbPersonId);
        return translated == null ? original : translated;
    }
}
