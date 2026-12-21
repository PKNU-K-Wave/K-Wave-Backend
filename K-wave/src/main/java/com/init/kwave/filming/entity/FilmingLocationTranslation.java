package com.init.kwave.filming.entity;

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
import java.util.Objects;

// 촬영지 장소 이름·시·도·장면 번역 (k_video_filming_location_translation.csv, en/ja/zh)
@Entity
@Table(name = "filming_location_translation")
@IdClass(FilmingLocationTranslation.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FilmingLocationTranslation {

    @Id
    @Column(name = "location_id")
    private Integer locationId;

    @Id
    @Column(name = "language", length = 5)
    private String language;

    @Column(name = "place_name", nullable = false, length = 200)
    private String placeName;

    @Column(name = "region", length = 50)
    private String region;

    @Column(name = "scene", length = 1000)
    private String scene;

    // 출처 (machine = Gemini 기계 번역, 사람 검수 전)
    @Column(name = "source", length = 50)
    private String source;

    public FilmingLocationTranslation(Integer locationId, String language, String placeName, String region,
                                      String scene, String source) {
        this.locationId = locationId;
        this.language = language;
        this.placeName = placeName;
        this.region = region;
        this.scene = scene;
        this.source = source;
    }

    // 새 번역으로 바꾸고, 하나라도 바뀌었으면 true
    public boolean update(String placeName, String region, String scene, String source) {
        if (this.placeName.equals(placeName) && Objects.equals(this.region, region)
                && Objects.equals(this.scene, scene) && Objects.equals(this.source, source)) {
            return false;
        }
        this.placeName = placeName;
        this.region = region;
        this.scene = scene;
        this.source = source;
        return true;
    }

    @NoArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private Integer locationId;
        private String language;

        public Key(Integer locationId, String language) {
            this.locationId = locationId;
            this.language = language;
        }
    }
}
