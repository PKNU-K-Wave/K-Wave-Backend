package com.init.kwave.food.entity;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

// 레시피 조리 방법. DB 에는 식품안전나라 원본 값(label)을 저장하고, API 는 코드로 주고받는다
public enum RecipeCookingMethod {
    BOIL("끓이기"),
    GRILL("굽기"),
    STIR_FRY("볶기"),
    STEAM("찌기"),
    FRY("튀기기"),
    ETC("기타");

    private final String label;

    RecipeCookingMethod(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static Optional<RecipeCookingMethod> fromLabel(String label) {
        return Arrays.stream(values()).filter(v -> v.label.equals(label)).findFirst();
    }

    // 대소문자를 무시하고 코드로 찾는다. 모르는 코드면 400
    public static RecipeCookingMethod fromCode(String code) {
        try {
            return valueOf(code.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("cookingMethod 는 " + Arrays.toString(values()) + " 중 하나여야 합니다: " + code);
        }
    }
}
