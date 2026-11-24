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

// 배우 이름 번역 (k_actor_name_translation.csv, en/ja/zh, TMDB 인물 이름 번역)
@Entity
@Table(name = "actor_translation")
@IdClass(ActorTranslation.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ActorTranslation {

    @Id
    @Column(name = "actor_id")
    private Integer actorId;

    @Id
    @Column(name = "language", length = 5)
    private String language;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    // 출처 (tmdb:zh-CN, tmdb:zh-TW→간체 변환, tmdb:en-US 대체 등)
    @Column(name = "source", length = 50)
    private String source;

    public ActorTranslation(Integer actorId, String language, String name, String source) {
        this.actorId = actorId;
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
        private Integer actorId;
        private String language;

        public Key(Integer actorId, String language) {
            this.actorId = actorId;
            this.language = language;
        }
    }
}
