package com.init.kwave.food.dto;

import com.init.kwave.foodscene.dto.FoodVideoResponse;

import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.entity.FoodTranslation;

import java.math.BigDecimal;
import java.util.List;

// 음식 상세. 이름·소개·주재료·맛·먹는 법은 요청 언어, 없으면 한국어. 레시피는 한국어만 있다
public record FoodDetailResponse(
        Integer foodId,
        String name,
        // 실제로 보여 준 글의 언어. 요청 언어 글이 없어 한국어로 대신 보여 주면 ko
        String resolvedLanguage,
        String nameKo,
        String nameRomanized,
        String categoryCode,
        String categoryName,
        String description,
        String ingredients,
        String taste,
        String howToEat,
        Integer spiceLevel,
        Boolean isVegetarian,
        Boolean containsPork,
        Boolean containsBeef,
        Boolean containsSeafood,
        // 영양성분은 servingSizeG(1인분) 기준, 식약처 식품영양성분 DB
        Integer servingSizeG,
        BigDecimal caloriesKcal,
        BigDecimal carbohydrateG,
        BigDecimal proteinG,
        BigDecimal fatG,
        BigDecimal sodiumMg,
        String imageUrl,
        String imageAuthor,
        String imageLicense,
        String imageSourceUrl,
        String wikidataId,
        Integer wikipediaLanguages,
        List<RecipeSummaryResponse> recipes,
        // 이 음식이 나온 작품과 장면 설명 (작품 속 음식 연결 FOOD_IN, 투표 수 많은 순), 없으면 빈 목록
        List<FoodVideoResponse> videos
) {
    // text·details 는 resolvedLanguage 의 글 (없으면 null)
    public static FoodDetailResponse from(Food food, ContentTranslation text, FoodTranslation details,
                                          String resolvedLanguage, String language, List<RecipeSummaryResponse> recipes,
                                          List<FoodVideoResponse> videos) {
        return new FoodDetailResponse(
                food.getContentId(),
                text == null ? food.getName() : text.getTitle(),
                resolvedLanguage,
                food.getName(),
                food.getNameRomanized(),
                food.getCategory().getCode(),
                food.getCategory().nameFor(language),
                text == null ? null : text.getDescription(),
                details == null ? null : details.getIngredients(),
                details == null ? null : details.getTaste(),
                details == null ? null : details.getHowToEat(),
                food.getSpiceLevel(),
                food.getIsVegetarian(),
                food.getContainsPork(),
                food.getContainsBeef(),
                food.getContainsSeafood(),
                food.getServingSizeG(),
                food.getCaloriesKcal(),
                food.getCarbohydrateG(),
                food.getProteinG(),
                food.getFatG(),
                food.getSodiumMg(),
                food.getImageUrl(),
                food.getImageAuthor(),
                food.getImageLicense(),
                food.getImageSourceUrl(),
                food.getWikidataId(),
                food.getWikipediaLanguages(),
                recipes,
                videos);
    }
}
