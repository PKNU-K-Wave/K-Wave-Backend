package com.init.kwave.video.entity;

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

// 감독 이름 번역 (k_director_name_translation.csv, en/ja/zh, TMDB 인물 이름 번역). 감독은 video.director_tmdb_id 로 찾는다
@Entity
@Table(name = "director_translation")
@IdClass(DirectorTranslation.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DirectorTranslation {

    @Id
    @Column(name = "tmdb_person_id")
    private Long tmdbPersonId;

    @Id
    @Column(name = "language", length = 5)
    private String language;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    // 출처 (tmdb:zh-CN, tmdb:zh-TW→간체 변환, tmdb:en-US 대체 등)
    @Column(name = "source", length = 50)
    private String source;

    public DirectorTranslation(Long tmdbPersonId, String language, String name, String source) {
        this.tmdbPersonId = tmdbPersonId;
        this.language = language;
        update(name, source);
    }

    public void update(String name, String source) {
        this.name = name;
        this.source = source;
    }

    @NoArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private Long tmdbPersonId;
        private String language;

        public Key(Long tmdbPersonId, String language) {
            this.tmdbPersonId = tmdbPersonId;
            this.language = language;
        }
    }
}
