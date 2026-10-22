package com.init.kwave.video.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 영화·드라마가 함께 쓰는 공통 장르 코드와 언어별 이름 (데이터는 Flyway V4 가 넣는다)
@Entity
@Table(name = "genre_code")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GenreCode {

    @Id
    @Column(name = "code", length = 30)
    private String code;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @Column(name = "name_ko", nullable = false, length = 50)
    private String nameKo;

    @Column(name = "name_en", nullable = false, length = 50)
    private String nameEn;

    @Column(name = "name_zh", nullable = false, length = 50)
    private String nameZh;

    @Column(name = "name_ja", nullable = false, length = 50)
    private String nameJa;

    // 요청 언어의 장르 이름 (모르는 언어면 영어)
    public String nameFor(String language) {
        return switch (language == null ? "" : language) {
            case "ko" -> nameKo;
            case "zh" -> nameZh;
            case "ja" -> nameJa;
            default -> nameEn;
        };
    }
}
