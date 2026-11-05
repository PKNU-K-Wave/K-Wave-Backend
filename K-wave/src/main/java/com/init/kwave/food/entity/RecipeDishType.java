package com.init.kwave.food.entity;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

// 레시피 요리 종류. DB 에는 식품안전나라 원본 값(label)을 저장하고, API 는 코드로 주고받는다
public enum RecipeDishType {
    SIDE("반찬"),
    ONE_DISH("일품"),
    DESSERT("후식"),
    RICE("밥"),
    SOUP("국&찌개"),
    ETC("기타");

    private final String label;

    RecipeDishType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static Optional<RecipeDishType> fromLabel(String label) {
        return Arrays.stream(values()).filter(v -> v.label.equals(label)).findFirst();
    }

    // 대소문자를 무시하고 코드로 찾는다. 모르는 코드면 400
    public static RecipeDishType fromCode(String code) {
        try {
            return valueOf(code.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("dishType 은 " + Arrays.toString(values()) + " 중 하나여야 합니다: " + code);
        }
    }
}
