package com.init.kwave.video.service;

import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.video.entity.CharacterNameTranslation;
import com.init.kwave.video.repository.CharacterNameTranslationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

// 배역 이름의 영문 표기를 한국어 원문 기준으로 한 번에 모은다. en·ja·zh 모두 같은 영문 표기를 쓴다
@Component
@RequiredArgsConstructor
public class CharacterNameLoader {

    private final CharacterNameTranslationRepository characterNameTranslationRepository;

    // 원문 배역 이름 → 영문 표기. 한국어 요청이거나 표기가 없으면 빠진다 (호출하는 쪽이 원문을 쓴다)
    public Map<String, String> names(Collection<String> characterNames, String language) {
        if (language == null || SupportedLanguage.KOREAN.equals(language)) {
            return Map.of();
        }
        Set<String> keys = characterNames.stream().filter(Objects::nonNull).map(CharacterNameLoader::key)
                .filter(key -> !key.isEmpty()).collect(Collectors.toSet());
        if (keys.isEmpty()) {
            return Map.of();
        }
        Map<String, String> englishByKey = characterNameTranslationRepository.findByNameKoIn(keys).stream()
                .collect(Collectors.toMap(CharacterNameTranslation::getNameKo, CharacterNameTranslation::getNameEn));
        Map<String, String> result = new HashMap<>();
        for (String name : characterNames) {
            String english = name == null ? null : englishByKey.get(key(name));
            if (english != null) {
                result.put(name, english);
            }
        }
        return result;
    }

    // 표기를 찾는 키: 앞뒤 공백을 지우고 연속 공백을 한 칸으로 (수집 스크립트와 같은 기준)
    public static String key(String characterName) {
        return characterName == null ? "" : characterName.trim().replaceAll("\\s+", " ");
    }
}
