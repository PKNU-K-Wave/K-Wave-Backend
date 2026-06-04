package com.init.kwave.artist.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "member")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "member_id")
    private Integer memberId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "artist_id", nullable = false)
    private Artist artist;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "photo_url", length = 500)
    private String photoUrl;

    @Builder
    public Member(
            Artist artist,
            String name,
            String photoUrl
    ) {
        this.artist = artist;
        this.name = name;
        this.photoUrl = photoUrl;
    }
}