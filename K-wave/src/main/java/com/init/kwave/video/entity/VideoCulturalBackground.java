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

// 작품 이해를 돕는 한국적 배경 설명 (영상 1건당 언어별 1행)
@Entity
@Table(name = "video_cultural_background")
@IdClass(VideoCulturalBackground.PK.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VideoCulturalBackground {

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

    @Column(name = "background_text", nullable = false, columnDefinition = "TEXT")
    private String backgroundText;

    @Builder
    private VideoCulturalBackground(Integer contentId, String language, String backgroundText) {
        this.contentId = contentId;
        this.language = language;
        this.backgroundText = backgroundText;
    }

    // 번역 데이터를 다시 적재할 때 배경 설명을 새 값으로 바꾼다
    public void changeText(String backgroundText) {
        this.backgroundText = backgroundText;
    }
}
