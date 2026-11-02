package com.init.kwave.artist.entity;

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

// 아티스트 소개·팬덤의 번역 (아티스트 1명당 언어별 1행, 한국어 원문은 artist 테이블)
@Entity
@Table(name = "artist_translation")
@IdClass(ArtistTranslation.PK.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ArtistTranslation {

    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PK implements Serializable {
        private Integer artistId;
        private String language;
    }

    @Id
    @Column(name = "artist_id")
    private Integer artistId;

    @Id
    @Column(name = "language", length = 5)
    private String language;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "fandom_name", length = 100)
    private String fandomName;

    @Column(name = "fandom_culture", columnDefinition = "TEXT")
    private String fandomCulture;

    @Builder
    private ArtistTranslation(Integer artistId, String language, String description,
                              String fandomName, String fandomCulture) {
        this.artistId = artistId;
        this.language = language;
        this.description = description;
        this.fandomName = fandomName;
        this.fandomCulture = fandomCulture;
    }

    // 번역 데이터를 다시 적재할 때 새 값으로 바꾼다
    public void changeText(String description, String fandomName, String fandomCulture) {
        this.description = description;
        this.fandomName = fandomName;
        this.fandomCulture = fandomCulture;
    }
}
