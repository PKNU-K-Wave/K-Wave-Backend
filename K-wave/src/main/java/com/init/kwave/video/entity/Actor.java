package com.init.kwave.video.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "actor")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Actor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "actor_id")
    private Integer actorId;

    @Column(name = "tmdb_person_id", unique = true)
    private Long tmdbPersonId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "profile_url", length = 500)
    private String profileUrl;

    @Builder
    private Actor(Long tmdbPersonId, String name, String profileUrl) {
        this.tmdbPersonId = tmdbPersonId;
        this.name = name;
        this.profileUrl = profileUrl;
    }
}
