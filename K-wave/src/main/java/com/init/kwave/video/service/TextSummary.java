package com.init.kwave.video.service;

import java.util.regex.Pattern;

// 목록 카드용으로 긴 줄거리를 정해진 글자 수까지만 잘라 말줄임표를 붙인다
final class TextSummary {

    static final int CARD_LENGTH = 120;
    private static final String ELLIPSIS = "…";
    // 줄바꿈·탭·연속 공백을 공백 하나로 합쳐 카드 레이아웃이 깨지지 않게 한다
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private TextSummary() {
    }

    // 공백을 정리한 뒤, 글자 수(코드 포인트 기준)가 limit 이하면 그대로, 넘으면 limit 까지 자르고 말줄임표를 붙인다
    static String shorten(String text, int limit) {
        if (text == null) {
            return null;
        }
        String trimmed = WHITESPACE.matcher(text.strip()).replaceAll(" ");
        if (trimmed.codePointCount(0, trimmed.length()) <= limit) {
            return trimmed;
        }
        int end = trimmed.offsetByCodePoints(0, limit);
        return trimmed.substring(0, end).stripTrailing() + ELLIPSIS;
    }
}
