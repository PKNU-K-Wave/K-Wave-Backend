package com.init.kwave.video.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "famous_line")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FamousLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "line_id")
    private Integer lineId;

    @Column(name = "content_id", nullable = false)
    private Integer contentId;

    @Column(name = "line_text", nullable = false, columnDefinition = "TEXT")
    private String lineText;

    @Builder
    private FamousLine(Integer contentId, String lineText) {
        this.contentId = contentId;
        this.lineText = lineText;
    }
}
