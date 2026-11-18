package com.init.kwave.trend.entity;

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

// 유행 아이템의 언어별 이름·설명·예문 뜻 (en, ja, zh)
@Entity
@Table(name = "trend_item_translation")
@IdClass(TrendItemTranslation.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TrendItemTranslation {

    @Id
    @Column(name = "trend_item_id")
    private Integer trendItemId;

    @Id
    @Column(name = "language", length = 5)
    private String language;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "example_meaning", length = 500)
    private String exampleMeaning;

    public TrendItemTranslation(Integer trendItemId, String language, String name, String description,
                                String exampleMeaning) {
        this.trendItemId = trendItemId;
        this.language = language;
        update(name, description, exampleMeaning);
    }

    public void update(String name, String description, String exampleMeaning) {
        this.name = name;
        this.description = description;
        this.exampleMeaning = exampleMeaning;
    }

    @NoArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private Integer trendItemId;
        private String language;

        public Key(Integer trendItemId, String language) {
            this.trendItemId = trendItemId;
            this.language = language;
        }
    }
}
