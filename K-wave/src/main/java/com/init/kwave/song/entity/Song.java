package com.init.kwave.song.entity;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.content.entity.Content;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Entity
@Table(name = "song")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Song {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "song_id")
    private Integer songId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "content_id", nullable = false)
    private Content content;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "artist_id", nullable = false)
    private Artist artist;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(name = "album_img_url", length = 500)
    private String albumImgUrl;

    @Column(name = "release_date")
    private LocalDate releaseDate;

    @Column(length = 255)
    private String featuring;

    @Builder
    public Song(
            Content content,
            Artist artist,
            String title,
            String albumImgUrl,
            LocalDate releaseDate,
            String featuring
    ) {
        this.content = content;
        this.artist = artist;
        this.title = title;
        this.albumImgUrl = albumImgUrl;
        this.releaseDate = releaseDate;
        this.featuring = featuring;
    }
}