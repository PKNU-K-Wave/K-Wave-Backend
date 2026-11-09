package com.init.kwave.video.entity;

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
@Table(name = "famous_line_translation")
@IdClass(FamousLineTranslation.PK.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FamousLineTranslation {

    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PK implements Serializable {
        private Integer lineId;
        private String language;
    }

    @Id
    @Column(name = "line_id")
    private Integer lineId;

    @Id
    @Column(name = "language", length = 5)
    private String language;

    @Column(name = "line_text", nullable = false, columnDefinition = "TEXT")
    private String lineText;

    @Builder
    private FamousLineTranslation(Integer lineId, String language, String lineText) {
        this.lineId = lineId;
        this.language = language;
        this.lineText = lineText;
    }

    // 명대사 번역 CSV 를 다시 적재할 때 새 값으로 바꾼다
    public void changeText(String lineText) {
        this.lineText = lineText;
    }
}
