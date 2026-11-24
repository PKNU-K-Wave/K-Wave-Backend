package com.init.kwave.video.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 배역 이름 영문 표기 (k_character_name_translation.csv). 같은 한국어 배역 이름은 같은 표기를 쓰고, en·ja·zh 화면 모두 이 값을 쓴다
@Entity
@Table(name = "character_name_translation")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CharacterNameTranslation {

    // 공백을 한 칸으로 정리한 한국어 원문 (CharacterNameLoader.key)
    @Id
    @Column(name = "name_ko", length = 255)
    private String nameKo;

    @Column(name = "name_en", nullable = false, length = 255)
    private String nameEn;

    // rule (로마자 규칙 변환) / gemini
    @Column(name = "method", length = 10)
    private String method;

    public CharacterNameTranslation(String nameKo, String nameEn, String method) {
        this.nameKo = nameKo;
        update(nameEn, method);
    }

    public void update(String nameEn, String method) {
        this.nameEn = nameEn;
        this.method = method;
    }
}
