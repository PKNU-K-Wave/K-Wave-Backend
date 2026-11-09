package com.init.kwave.food.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

// 음식의 주재료·맛·먹는 법 (음식 1개당 언어별 1행, ko 포함. 이름·소개는 content_translation)
@Entity
@Table(name = "food_translation")
@IdClass(FoodTranslation.PK.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FoodTranslation {

    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PK implements Serializable {
        private Integer contentId;
        private String language;
    }

    @Id
    @Column(name = "content_id")
    private Integer contentId;

    @Id
    @Column(name = "language", length = 5)
    private String language;

    @Column(name = "ingredients", columnDefinition = "TEXT")
    private String ingredients;

    @Column(name = "taste", columnDefinition = "TEXT")
    private String taste;

    @Column(name = "how_to_eat", columnDefinition = "TEXT")
    private String howToEat;

    @Builder
    private FoodTranslation(Integer contentId, String language, String ingredients, String taste, String howToEat) {
        this.contentId = contentId;
        this.language = language;
        this.ingredients = ingredients;
        this.taste = taste;
        this.howToEat = howToEat;
    }

    // 번역 데이터를 다시 적재할 때 새 값으로 바꾼다
    public void changeText(String ingredients, String taste, String howToEat) {
        this.ingredients = ingredients;
        this.taste = taste;
        this.howToEat = howToEat;
    }
}
