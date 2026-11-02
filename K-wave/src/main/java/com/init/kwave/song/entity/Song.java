package com.init.kwave.song.entity;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.content.entity.Content;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.util.Map;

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

    // 아래 장르·분위기는 k_music_genre.csv 로 따로 채운다 (곡 적재 시점엔 비어 있음)
    @Column(name = "genre_main", length = 20)
    private String genreMain;

    @Column(name = "genre_sub", length = 100)
    private String genreSub;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "genre_scores")
    private Map<String, Double> genreScores;

    @Column(name = "mood_main", length = 20)
    private String moodMain;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "mood_scores")
    private Map<String, Double> moodScores;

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

    // Last.fm 청취자 수 (인기 지표, 못 찾으면 null)
    @Column(name = "lastfm_listeners")
    private Integer lastfmListeners;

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

    // k_music_genre.csv 한 행으로 장르·분위기를 덮어쓴다 (재적재해도 결과가 같다)
    public void updateGenreMood(
            String genreMain,
            String genreSub,
            Map<String, Double> genreScores,
            String moodMain,
            Map<String, Double> moodScores
    ) {
        this.genreMain = genreMain;
        this.genreSub = genreSub;
        this.genreScores = genreScores;
        this.moodMain = moodMain;
        this.moodScores = moodScores;
    }

    // k_song_popularity.csv 로 인기 지표를 덮어쓴다. CSV 에 없는 곡은 null (재적재해도 결과가 같다)
    public void updateLastfmListeners(Integer lastfmListeners) {
        this.lastfmListeners = lastfmListeners;
    }
}