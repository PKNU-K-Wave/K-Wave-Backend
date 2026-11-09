package com.init.kwave.food.entity;

import com.init.kwave.content.entity.Content;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

// 대표 한식 (K-Wave-Data k_food.csv). 이름·소개의 언어별 글은 content_translation, food_translation
@Entity
@Table(name = "food")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Food {

    @Id
    @Column(name = "content_id")
    private Integer contentId;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "content_id")
    private Content content;

    @Column(name = "external_food_id", nullable = false, unique = true, length = 20)
    private String externalFoodId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "name_romanized", length = 100)
    private String nameRomanized;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_code", nullable = false)
    private FoodCategory category;

    @Column(name = "spice_level")
    private Integer spiceLevel;

    @Column(name = "is_vegetarian", nullable = false)
    private Boolean isVegetarian;

    @Column(name = "contains_pork", nullable = false)
    private Boolean containsPork;

    @Column(name = "contains_beef", nullable = false)
    private Boolean containsBeef;

    @Column(name = "contains_seafood", nullable = false)
    private Boolean containsSeafood;

    @Column(name = "serving_size_g")
    private Integer servingSizeG;

    @Column(name = "calories_kcal", precision = 7, scale = 1)
    private BigDecimal caloriesKcal;

    @Column(name = "carbohydrate_g", precision = 7, scale = 1)
    private BigDecimal carbohydrateG;

    @Column(name = "protein_g", precision = 7, scale = 1)
    private BigDecimal proteinG;

    @Column(name = "fat_g", precision = 7, scale = 1)
    private BigDecimal fatG;

    @Column(name = "sodium_mg", precision = 7, scale = 1)
    private BigDecimal sodiumMg;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "image_author", length = 255)
    private String imageAuthor;

    @Column(name = "image_license", length = 100)
    private String imageLicense;

    @Column(name = "image_source_url", length = 500)
    private String imageSourceUrl;

    @Column(name = "wikidata_id", length = 20)
    private String wikidataId;

    @Column(name = "wikipedia_languages", nullable = false)
    private Integer wikipediaLanguages;

    @Builder
    private Food(Content content, String externalFoodId, Details details) {
        this.content = content;
        this.externalFoodId = externalFoodId;
        update(details);
    }

    // k_food.csv 한 행으로 음식 정보를 덮어쓴다 (재적재해도 결과가 같다)
    public void update(Details details) {
        this.name = details.name();
        this.nameRomanized = details.nameRomanized();
        this.category = details.category();
        this.spiceLevel = details.spiceLevel();
        this.isVegetarian = details.isVegetarian();
        this.containsPork = details.containsPork();
        this.containsBeef = details.containsBeef();
        this.containsSeafood = details.containsSeafood();
        this.servingSizeG = details.servingSizeG();
        this.caloriesKcal = details.caloriesKcal();
        this.carbohydrateG = details.carbohydrateG();
        this.proteinG = details.proteinG();
        this.fatG = details.fatG();
        this.sodiumMg = details.sodiumMg();
        this.imageUrl = details.imageUrl();
        this.imageAuthor = details.imageAuthor();
        this.imageLicense = details.imageLicense();
        this.imageSourceUrl = details.imageSourceUrl();
        this.wikidataId = details.wikidataId();
        this.wikipediaLanguages = details.wikipediaLanguages();
    }

    // CSV 에서 읽은 음식 정보 (외부 ID·content 를 뺀 나머지)
    public record Details(
            String name,
            String nameRomanized,
            FoodCategory category,
            Integer spiceLevel,
            boolean isVegetarian,
            boolean containsPork,
            boolean containsBeef,
            boolean containsSeafood,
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
            int wikipediaLanguages
    ) {
    }
}
