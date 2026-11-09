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

    // 작품 안 명대사 순번 (1, 2 ...). (content_id, line_order) 로 대사 하나를 찾는다
    @Column(name = "line_order", nullable = false)
    private Integer lineOrder;

    @Column(name = "line_text", nullable = false, columnDefinition = "TEXT")
    private String lineText;

    @Builder
    private FamousLine(Integer contentId, Integer lineOrder, String lineText) {
        this.contentId = contentId;
        this.lineOrder = lineOrder;
        this.lineText = lineText;
    }

    // 명대사 CSV 를 다시 적재할 때 같은 순번의 대사를 새 값으로 바꾼다
    public void changeText(String lineText) {
        this.lineText = lineText;
    }
}
