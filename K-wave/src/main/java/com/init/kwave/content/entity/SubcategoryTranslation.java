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
@Table(name = "subcategory_translation")
@IdClass(SubcategoryTranslation.PK.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubcategoryTranslation {

    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PK implements Serializable {
        private Integer subcategoryId;
        private String language;
    }

    @Id
    @Column(name = "subcategory_id")
    private Integer subcategoryId;

    @Id
    @Column(name = "language", length = 5)
    private String language;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Builder
    private SubcategoryTranslation(Integer subcategoryId, String language, String name) {
        this.subcategoryId = subcategoryId;
        this.language = language;
        this.name = name;
    }
}
