package com.init.kwave.video.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Objects;

// 작품별 유튜브 예고편 (k_video_trailer.csv). 작품 하나에 한 줄
@Entity
@Table(name = "video_trailer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VideoTrailer {

    @Id
    @Column(name = "content_id")
    private Integer contentId;

    @Column(name = "youtube_key", nullable = false, length = 11)
    private String youtubeKey;

    @Column(name = "kind", nullable = false, length = 10)
    private String kind;

    @Column(name = "language", length = 5)
    private String language;

    @Column(name = "name", length = 300)
    private String name;

    public VideoTrailer(Integer contentId, String youtubeKey, String kind, String language, String name) {
        this.contentId = contentId;
        this.youtubeKey = youtubeKey;
        this.kind = kind;
        this.language = language;
        this.name = name;
    }

    // 다른 줄의 영상 정보로 바꾸고, 하나라도 바뀌었으면 true
    public boolean changeTo(VideoTrailer other) {
        if (sameVideo(other)) {
            return false;
        }
        this.youtubeKey = other.youtubeKey;
        this.kind = other.kind;
        this.language = other.language;
        this.name = other.name;
        return true;
    }

    // 영상 번호·종류·언어·이름이 모두 같은지
    private boolean sameVideo(VideoTrailer other) {
        return youtubeKey.equals(other.youtubeKey) && kind.equals(other.kind)
                && Objects.equals(language, other.language) && Objects.equals(name, other.name);
    }
}
