package com.init.kwave.favorite.entity;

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
import java.time.LocalDateTime;

@Entity
@Table(name = "favorite")
@IdClass(Favorite.PK.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Favorite {

    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PK implements Serializable {
        private Integer userId;
        private Integer contentId;
    }

    @Id
    @Column(name = "user_id")
    private Integer userId;

    @Id
    @Column(name = "content_id")
    private Integer contentId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Builder
    private Favorite(Integer userId, Integer contentId, LocalDateTime createdAt) {
        this.userId = userId;
        this.contentId = contentId;
        this.createdAt = createdAt;
    }
}
