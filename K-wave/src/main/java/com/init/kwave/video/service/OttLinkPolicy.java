package com.init.kwave.video.service;

import java.util.Map;

// OTT 바로가기로 받아들이는 OTT 와 주소 규칙. 여기 없는 OTT·주소는 사이트 버튼에 들어가지 않는다
public final class OttLinkPolicy {

    // OTT 이름 → 그 OTT 공식 주소 앞부분
    static final Map<String, String> ALLOWED_URL_PREFIXES = Map.of(
            "netflix", "https://www.netflix.com/title/",
            "disney", "https://www.disneyplus.com/");
    private static final int MAX_URL_LENGTH = 500;

    private OttLinkPolicy() {
    }

    // 허용된 OTT 이고, 주소가 그 OTT 공식 주소로 시작하며 뒤에 작품 ID 가 있고 공백 없이 500자 이하인지
    public static boolean isAllowed(String provider, String url) {
        String prefix = provider == null ? null : ALLOWED_URL_PREFIXES.get(provider);
        if (prefix == null || url == null || url.length() > MAX_URL_LENGTH) {
            return false;
        }
        return url.startsWith(prefix) && url.length() > prefix.length() && url.chars().noneMatch(Character::isWhitespace);
    }
}
