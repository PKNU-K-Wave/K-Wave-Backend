package com.init.kwave.video.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

// 작품별 내용이 비슷한 작품 한 줄 (k_video_similar.csv, #167). 기준 작품과 비슷한 작품 쌍이 키
@Entity
@Table(name = "video_similar")
@IdClass(VideoSimilar.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VideoSimilar {

    @Id
    @Column(name = "content_id")
    private Integer contentId;

    @Id
    @Column(name = "similar_content_id")
    private Integer similarContentId;

    // 같은 유형(드라마·영화) 안에서의 순위 (1 = 가장 비슷함)
    @Column(name = "rank_no", nullable = false)
    private Integer rankNo;

    // 코사인 유사도
    @Column(name = "score", nullable = false)
    private Double score;

    public VideoSimilar(Integer contentId, Integer similarContentId, Integer rankNo, Double score) {
        this.contentId = contentId;
        this.similarContentId = similarContentId;
        this.rankNo = rankNo;
        this.score = score;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private Integer contentId;
        private Integer similarContentId;
    }
}
