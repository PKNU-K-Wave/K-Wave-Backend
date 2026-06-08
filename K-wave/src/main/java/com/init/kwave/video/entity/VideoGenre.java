package com.init.kwave.video.entity;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@Entity
@Table(name = "video_genre")
@IdClass(VideoGenre.PK.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VideoGenre {
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PK implements Serializable {
        private Integer contentId;
        private Integer genreId;
    }

    @Id
    @Column(name = "content_id")
    private Integer contentId;

    @Id
    @Column(name = "genre_id")
    private Integer genreId;

    @Builder
    private VideoGenre(
            Integer contentId,
            Integer genreId
    ) {
        this.contentId = contentId;
        this.genreId = genreId;
    }

}
