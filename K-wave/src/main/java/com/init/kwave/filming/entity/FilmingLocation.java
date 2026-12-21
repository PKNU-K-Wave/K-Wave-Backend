package com.init.kwave.filming.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Objects;

// 작품 촬영지 (k_video_filming_location.csv). 작품 + 장소 이름이 한 곳
@Entity
@Table(name = "filming_location",
        uniqueConstraints = @UniqueConstraint(name = "UK_filming_location_place", columnNames = {"content_id", "place_name"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FilmingLocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "location_id")
    private Integer locationId;

    @Column(name = "content_id", nullable = false)
    private Integer contentId;

    @Column(name = "place_name", nullable = false, length = 100)
    private String placeName;

    // 시·도 (서울, 경기, 전북 …)
    @Column(name = "region", length = 10)
    private String region;

    // 그 장소에서 찍은 장면 (한국어 원문)
    @Column(name = "scene", length = 500)
    private String scene;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "map_url", nullable = false, length = 500)
    private String mapUrl;

    // CSV 에 나온 순서 (작품 안에서)
    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    public FilmingLocation(Integer contentId, String placeName, String region, String scene, Double latitude,
                           Double longitude, String imageUrl, String mapUrl, Integer sortOrder) {
        this.contentId = contentId;
        this.placeName = placeName;
        this.region = region;
        this.scene = scene;
        this.latitude = latitude;
        this.longitude = longitude;
        this.imageUrl = imageUrl;
        this.mapUrl = mapUrl;
        this.sortOrder = sortOrder;
    }

    // 같은 작품·장소의 새 줄 값으로 바꾸고, 하나라도 바뀌었으면 true
    public boolean changeTo(FilmingLocation other) {
        if (Objects.equals(region, other.region) && Objects.equals(scene, other.scene)
                && Objects.equals(latitude, other.latitude) && Objects.equals(longitude, other.longitude)
                && Objects.equals(imageUrl, other.imageUrl) && mapUrl.equals(other.mapUrl)
                && sortOrder.equals(other.sortOrder)) {
            return false;
        }
        this.region = other.region;
        this.scene = other.scene;
        this.latitude = other.latitude;
        this.longitude = other.longitude;
        this.imageUrl = other.imageUrl;
        this.mapUrl = other.mapUrl;
        this.sortOrder = other.sortOrder;
        return true;
    }
}
