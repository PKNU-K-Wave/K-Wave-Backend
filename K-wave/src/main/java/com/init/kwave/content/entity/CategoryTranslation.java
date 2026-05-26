package com.init.kwave.content.entity;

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

@Entity
@Table(name = "category_translation")
@IdClass(CategoryTranslation.PK.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CategoryTranslation {

    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PK implements Serializable {
        private Integer categoryId;
        private String language;
    }

    @Id
    @Column(name = "category_id")
    private Integer categoryId;

    @Id
    @Column(name = "language", length = 5)
    private String language;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Builder
    private CategoryTranslation(Integer categoryId, String language, String name) {
        this.categoryId = categoryId;
        this.language = language;
        this.name = name;
    }
}
