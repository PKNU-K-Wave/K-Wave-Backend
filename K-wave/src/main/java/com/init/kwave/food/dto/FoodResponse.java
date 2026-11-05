package com.init.kwave.food.dto;

import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.food.entity.Food;

import java.math.BigDecimal;

// 음식 목록 카드. foodId 는 content_id (찜·관계와 같은 ID)
public record FoodResponse(
        Integer foodId,
        String name,
        // 실제로 보여 준 이름의 언어. 번역이 없어 한국어로 대신 보여 주면 ko
        String resolvedLanguage,
        String nameKo,
        String nameRomanized,
        String categoryCode,
        String categoryName,
        Integer spiceLevel,
        Boolean isVegetarian,
        Boolean containsPork,
        Boolean containsBeef,
        Boolean containsSeafood,
        BigDecimal caloriesKcal,
        String imageUrl,
        String imageAuthor,
        String imageLicense,
        String imageSourceUrl,
        // 위키백과 언어판 수 (외국에 알려진 정도, 인기순 정렬 기준)
        Integer wikipediaLanguages
) {
    // translatedName 은 요청 언어 이름(content_translation). 없으면 한국어 이름을 쓴다
    public static FoodResponse from(Food food, String translatedName, String language) {
        return new FoodResponse(
                food.getContentId(),
                translatedName == null ? food.getName() : translatedName,
                translatedName == null ? SupportedLanguage.KOREAN : language,
                food.getName(),
                food.getNameRomanized(),
                food.getCategory().getCode(),
                food.getCategory().nameFor(language),
                food.getSpiceLevel(),
                food.getIsVegetarian(),
                food.getContainsPork(),
                food.getContainsBeef(),
                food.getContainsSeafood(),
                food.getCaloriesKcal(),
                food.getImageUrl(),
                food.getImageAuthor(),
                food.getImageLicense(),
                food.getImageSourceUrl(),
                food.getWikipediaLanguages());
    }
}
