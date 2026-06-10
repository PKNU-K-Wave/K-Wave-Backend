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

    @Builder
    public Artist(
            Content content,
            String name,
            Boolean isGroup,
            String repImgUrl,
            String fandomName,
            String instagramUrl,
            String externalArtistId
    ) {
        this.content = content;
        this.name = name;
        this.isGroup = isGroup;
        this.repImgUrl = repImgUrl;
        this.fandomName = fandomName;
        this.instagramUrl = instagramUrl;
        this.externalArtistId = externalArtistId;
    }
}