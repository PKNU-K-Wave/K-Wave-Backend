package com.init.kwave.video.service;

// 목록 카드용으로 긴 줄거리를 정해진 글자 수까지만 잘라 말줄임표를 붙인다
final class TextSummary {

    static final int CARD_LENGTH = 120;
    private static final String ELLIPSIS = "…";

    private TextSummary() {
    }

    // 글자 수(코드 포인트 기준)가 limit 이하면 그대로, 넘으면 limit 까지 자르고 말줄임표를 붙인다
    static String shorten(String text, int limit) {
        if (text == null) {
            return null;
        }
        String trimmed = text.strip();
        if (trimmed.codePointCount(0, trimmed.length()) <= limit) {
            return trimmed;
        }
        int end = trimmed.offsetByCodePoints(0, limit);
        return trimmed.substring(0, end).stripTrailing() + ELLIPSIS;
    }
}
