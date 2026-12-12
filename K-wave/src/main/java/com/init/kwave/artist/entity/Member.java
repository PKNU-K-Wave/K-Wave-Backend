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

    // 이 멤버의 솔로 아티스트 (없으면 null)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "solo_artist_id")
    private Artist soloArtist;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "name_en", length = 100)
    private String nameEn;

    @Column(name = "member_order", nullable = false)
    private Integer memberOrder;

    @Column(name = "is_former", nullable = false)
    private Boolean isFormer;

    @Column(name = "photo_url", length = 1000)
    private String photoUrl;

    @Column(name = "photo_source", length = 50)
    private String photoSource;

    @Column(name = "photo_author", length = 255)
    private String photoAuthor;

    @Column(name = "photo_license", length = 100)
    private String photoLicense;

    @Column(name = "photo_page", length = 1000)
    private String photoPage;

    @Builder
    public Member(
            Artist artist,
            String name,
            String photoUrl,
            Details details
    ) {
        this.artist = artist;
        this.name = name;
        this.photoUrl = photoUrl;
        this.memberOrder = 0;
        this.isFormer = false;
        if (details != null) {
            update(details);
        }
    }

    // 멤버 CSV 한 행의 값으로 덮어쓴다 (이름은 아티스트 안에서 멤버를 찾는 키라 바꾸지 않는다)
    public void update(Details details) {
        this.nameEn = details.nameEn();
        this.memberOrder = details.memberOrder();
        this.isFormer = details.former();
        this.photoUrl = details.photoUrl();
        this.photoSource = details.photoSource();
        this.photoAuthor = details.photoAuthor();
        this.photoLicense = details.photoLicense();
        this.photoPage = details.photoPage();
    }

    // 멤버 CSV 의 solo_artist_id 로 연결한다 (null 이면 연결을 끊는다)
    public void linkSoloArtist(Artist soloArtist) {
        this.soloArtist = soloArtist;
    }

    public record Details(
            String nameEn,
            int memberOrder,
            boolean former,
            String photoUrl,
            String photoSource,
            String photoAuthor,
            String photoLicense,
            String photoPage
    ) {
    }
}
