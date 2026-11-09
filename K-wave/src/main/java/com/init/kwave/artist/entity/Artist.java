package com.init.kwave.artist.entity;

import com.init.kwave.content.entity.Content;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "artist")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Artist {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "artist_id")
    private Integer artistId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "content_id", nullable = false)
    private Content content;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "is_group", nullable = false)
    private Boolean isGroup;

    @Column(name = "rep_img_url", length = 500)
    private String repImgUrl;

    @Column(name = "fandom_name", length = 100)
    private String fandomName;

    @Column(name = "instagram_url", length = 500)
    private String instagramUrl;

    @OneToMany(mappedBy = "artist")
    private List<Member> members = new ArrayList<>();

    // Song <-> Artist 매핑 컬럼
    @Column(name = "external_artist_id", nullable = false, unique = true)
    private String externalArtistId;

    @Column(name = "itunes_id", length = 50)
    private String itunesId;

    @Column(name = "generation", length = 10)
    private String generation;

    @Column(name = "debut_year")
    private Integer debutYear;

    @Column(name = "agency", length = 100)
    private String agency;

    // CSV genres, 쉼표로 구분된 원본 텍스트 그대로 저장 (정규화·필터링은 추후 과제)
    @Column(name = "genres", length = 255)
    private String genres;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "fandom_culture", columnDefinition = "TEXT")
    private String fandomCulture;

    @Column(name = "track_total")
    private Integer trackTotal;

    // Last.fm 상위 5곡 평균 청취자 수 (인기 지표, 못 찾으면 null)
    @Column(name = "lastfm_listeners")
    private Integer lastfmListeners;

    @Builder
    public Artist(
            Content content,
            String name,
            Boolean isGroup,
            String repImgUrl,
            String fandomName,
            String instagramUrl,
            String externalArtistId,
            String itunesId,
            String generation,
            Integer debutYear,
            String agency,
            String genres,
            String description,
            String fandomCulture,
            Integer trackTotal
    ) {
        this.content = content;
        this.name = name;
        this.isGroup = isGroup;
        this.repImgUrl = repImgUrl;
        this.fandomName = fandomName;
        this.instagramUrl = instagramUrl;
        this.externalArtistId = externalArtistId;
        this.itunesId = itunesId;
        this.generation = generation;
        this.debutYear = debutYear;
        this.agency = agency;
        this.genres = genres;
        this.description = description;
        this.fandomCulture = fandomCulture;
        this.trackTotal = trackTotal;
    }

    // k_artist_popularity.csv 로 인기 지표를 덮어쓴다. CSV 에 없는 아티스트는 null (재적재해도 결과가 같다)
    public void updateLastfmListeners(Integer lastfmListeners) {
        this.lastfmListeners = lastfmListeners;
    }

    // 멤버가 적재된 아티스트는 그룹이다 (원본 CSV 의 group_or_solo 가 빈칸이라 솔로로 들어간 경우를 바로잡는다)
    public void markAsGroup() {
        this.isGroup = true;
    }
}