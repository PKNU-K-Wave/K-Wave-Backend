package com.init.kwave.common.util;

import java.util.Locale;
import java.util.Set;

// 서비스가 지원하는 언어(ko·en·zh·ja) 요청값을 검증하고 소문자로 정규화한다 (허용 밖이면 400)
public final class SupportedLanguage {

    public static final String KOREAN = "ko";

    private static final Set<String> LANGUAGES = Set.of("ko", "en", "zh", "ja");

    private SupportedLanguage() {
    }

    // lang 을 소문자로 바꿔 돌려준다. 비어 있으면 defaultLanguage, 허용 밖이면 IllegalArgumentException
    public static String normalize(String lang, String defaultLanguage) {
        if (lang == null || lang.isBlank()) {
            return defaultLanguage;
        }
        String normalized = lang.trim().toLowerCase(Locale.ROOT);
        if (!LANGUAGES.contains(normalized)) {
            throw new IllegalArgumentException("lang 은 ko, en, zh, ja 중 하나여야 합니다: " + lang);
        }
        return normalized;
    }
}
