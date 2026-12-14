package com.init.kwave.video.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

// 작품별 OTT 바로가기 주소 (k_video_ott.csv). 작품 하나에 OTT 마다 한 줄
@Entity
@Table(name = "video_ott_link")
@IdClass(VideoOttLink.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VideoOttLink {

    @Id
    @Column(name = "content_id")
    private Integer contentId;

    @Id
    @Column(name = "provider", length = 20)
    private String provider;

    @Column(name = "url", nullable = false, length = 500)
    private String url;

    public VideoOttLink(Integer contentId, String provider, String url) {
        this.contentId = contentId;
        this.provider = provider;
        this.url = url;
    }

    // 주소를 새 값으로 바꾸고, 바뀌었으면 true
    public boolean changeUrl(String newUrl) {
        if (url.equals(newUrl)) {
            return false;
        }
        this.url = newUrl;
        return true;
    }

    @NoArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private Integer contentId;
        private String provider;

        public Key(Integer contentId, String provider) {
            this.contentId = contentId;
            this.provider = provider;
        }
    }
}
