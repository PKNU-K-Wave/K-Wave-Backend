package com.init.kwave.video.service;

// 명대사 원문·번역 적재가 같이 쓰는 CSV 값 변환
final class CsvValues {

    private CsvValues() {
    }

    static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    // 1 이상 정수면 그 값, 비었거나 숫자가 아니거나 0 이하면 null
    static Integer positiveInt(String value) {
        String trimmed = trimToNull(value);
        if (trimmed == null || !trimmed.chars().allMatch(Character::isDigit) || trimmed.length() > 9) {
            return null;
        }
        int number = Integer.parseInt(trimmed);
        return number >= 1 ? number : null;
    }
}
