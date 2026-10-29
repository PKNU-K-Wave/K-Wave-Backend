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
@Table(name = "content_translation")
@IdClass(ContentTranslation.PK.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContentTranslation {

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

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Builder
    private ContentTranslation(Integer contentId, String language, String title, String description) {
        this.contentId = contentId;
        this.language = language;
        this.title = title;
        this.description = description;
    }

    // 번역 데이터를 다시 적재할 때 제목과 설명을 새 값으로 바꾼다
    public void changeText(String title, String description) {
        this.title = title;
        this.description = description;
    }
}
