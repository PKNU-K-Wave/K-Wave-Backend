package com.init.kwave.video.entity;

import com.init.kwave.content.entity.Content;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "video")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Video {

    @Id
    @Column(name = "content_id")
    private Integer contentId;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "content_id")
    private Content content;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "release_date")
    private LocalDate releaseDate;

    @Column(name = "director", length = 100)
    private String director;

    @Column(name = "poster_url", columnDefinition = "TEXT")
    private String posterUrl;

    @Column(name = "vote_count")
    private Integer voteCount;

    @Column(name = "vote_average", precision = 5, scale = 3)
    private BigDecimal voteAverage;

    @Column(name = "season_count")
    private Integer seasonCount;

    @Column(name = "total_episodes")
    private Integer totalEpisodes;

    @Column(name = "season_info", columnDefinition = "TEXT")
    private String seasonInfo;

    @Builder
    private Video(Content content, String type, String title, String genre,
                  LocalDate releaseDate, String director, String posterUrl,
                  Integer voteCount, BigDecimal voteAverage,
                  Integer seasonCount, Integer totalEpisodes, String seasonInfo) {
        this.seasonCount = seasonCount;
        this.totalEpisodes = totalEpisodes;
        this.seasonInfo = seasonInfo;
        this.content = content;
        this.title = title;
        this.releaseDate = releaseDate;
        this.director = director;
        this.posterUrl = posterUrl;
        this.voteCount = voteCount;
        this.voteAverage = voteAverage;
    }
}
