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
@Table(name = "video_actor")
@IdClass(VideoActor.PK.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VideoActor {

    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PK implements Serializable {
        private Integer actorId;
        private Integer contentId;
    }

    @Id
    @Column(name = "actor_id")
    private Integer actorId;

    @Id
    @Column(name = "content_id")
    private Integer contentId;

    @Column(name = "character_name")
    private String characterName;

    @Builder
    private VideoActor(Integer actorId, Integer contentId, String characterName) {
        this.actorId = actorId;
        this.contentId = contentId;
        this.characterName = characterName;
    }
}
