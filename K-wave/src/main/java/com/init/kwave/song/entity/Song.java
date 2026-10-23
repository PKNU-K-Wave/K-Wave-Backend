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

    // CSV music_id 매핑 컬럼 (재적재 시 중복 방지용)
    @Column(name = "external_music_id", nullable = false, unique = true)
    private String externalMusicId;

    @Column(name = "itunes_track_id", length = 50)
    private String itunesTrackId;

    // CSV genre, 원본 텍스트 그대로 저장 (정규화·필터링은 추후 과제)
    @Column(name = "genre", length = 50)
    private String genre;

    // CSV track_time("3:37")을 초 단위로 변환해서 저장
    @Column(name = "track_seconds")
    private Integer trackSeconds;

    @Column(name = "record_type", length = 20)
    private String recordType;

    @Column(name = "track_position")
    private Integer trackPosition;

    @Column(name = "track_count")
    private Integer trackCount;

    @Column(name = "is_title_track", nullable = false)
    private Boolean isTitleTrack = false;

    @Column(name = "preview_url", length = 500)
    private String previewUrl;

    @Builder
    public Song(
            Content content,
            Artist artist,
            String title,
            String albumImgUrl,
            LocalDate releaseDate,
            String featuring,
            String externalMusicId,
            String itunesTrackId,
            String genre,
            Integer trackSeconds,
            String recordType,
            Integer trackPosition,
            Integer trackCount,
            Boolean isTitleTrack,
            String previewUrl
    ) {
        this.content = content;
        this.artist = artist;
        this.title = title;
        this.albumImgUrl = albumImgUrl;
        this.releaseDate = releaseDate;
        this.featuring = featuring;
        this.externalMusicId = externalMusicId;
        this.itunesTrackId = itunesTrackId;
        this.genre = genre;
        this.trackSeconds = trackSeconds;
        this.recordType = recordType;
        this.trackPosition = trackPosition;
        this.trackCount = trackCount;
        this.isTitleTrack = isTitleTrack == null ? false : isTitleTrack;
        this.previewUrl = previewUrl;
    }
}