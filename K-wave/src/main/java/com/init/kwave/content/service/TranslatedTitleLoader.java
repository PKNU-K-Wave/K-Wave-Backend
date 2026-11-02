package com.init.kwave.content.service;

import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentTranslationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// 곡 제목·아티스트 이름처럼 원문이 각 테이블에 있고 번역만 content_translation 에 있는 콘텐츠의 번역 제목을 모아 온다
@Component
@RequiredArgsConstructor
public class TranslatedTitleLoader {

    private final ContentTranslationRepository contentTranslationRepository;

    // 요청 언어의 번역 제목을 contentId 별로 모은다. 한국어 요청이면 원문을 쓰므로 비어 있다
    public Map<Integer, String> titles(Collection<Integer> contentIds, String language) {
        if (contentIds.isEmpty() || SupportedLanguage.KOREAN.equals(language)) {
            return Map.of();
        }
        List<Integer> distinctIds = contentIds.stream().distinct().toList();
        return contentTranslationRepository.findByContentIdInAndLanguage(distinctIds, language).stream()
                .collect(Collectors.toMap(ContentTranslation::getContentId, ContentTranslation::getTitle));
    }
}
