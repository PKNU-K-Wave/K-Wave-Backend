package com.init.kwave.food.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

// 레시피 이름·재료·팁·해시태그 번역 (k_recipe_translation.csv, en/ja/zh)
@Entity
@Table(name = "recipe_translation")
@IdClass(RecipeTranslation.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecipeTranslation {

    @Id
    @Column(name = "recipe_id")
    private Integer recipeId;

    @Id
    @Column(name = "language", length = 5)
    private String language;

    @Column(name = "name", nullable = false, length = 300)
    private String name;

    @Column(name = "ingredients", columnDefinition = "TEXT")
    private String ingredients;

    @Column(name = "tip", columnDefinition = "TEXT")
    private String tip;

    @Column(name = "hash_tag", length = 200)
    private String hashTag;

    public RecipeTranslation(Integer recipeId, String language, String name, String ingredients, String tip, String hashTag) {
        this.recipeId = recipeId;
        this.language = language;
        update(name, ingredients, tip, hashTag);
    }

    public void update(String name, String ingredients, String tip, String hashTag) {
        this.name = name;
        this.ingredients = ingredients;
        this.tip = tip;
        this.hashTag = hashTag;
    }

    @NoArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private Integer recipeId;
        private String language;

        public Key(Integer recipeId, String language) {
            this.recipeId = recipeId;
            this.language = language;
        }
    }
}
