package com.init.kwave.trend.entity;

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

// 유행 아이템의 언어별 이름·설명·예문 뜻 (en, ja, zh)
@Entity
@Table(name = "trend_item_translation")
@IdClass(TrendItemTranslation.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TrendItemTranslation {

    @Id
    @Column(name = "trend_item_id")
    private Integer trendItemId;

    @Id
    @Column(name = "language", length = 5)
    private String language;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "example_meaning", length = 500)
    private String exampleMeaning;

    // 사람 검수 전 자동 번역 (후보 승인 시 서버가 만든 번역)
    @Column(name = "machine_translated", nullable = false)
    private boolean machineTranslated;

    public TrendItemTranslation(Integer trendItemId, String language, String name, String description,
                                String exampleMeaning) {
        this.trendItemId = trendItemId;
        this.language = language;
        update(name, description, exampleMeaning);
    }

    // CSV 로 넣은 번역은 사람이 검수한 것으로 본다
    public void update(String name, String description, String exampleMeaning) {
        this.name = name;
        this.description = description;
        this.exampleMeaning = exampleMeaning;
        this.machineTranslated = false;
    }

    // 내보낸 CSV 를 다시 적재할 때 검수 전 표시(machine_translated=Y)를 유지한다
    public void markMachineTranslated(boolean machineTranslated) {
        this.machineTranslated = machineTranslated;
    }

    public static TrendItemTranslation machine(Integer trendItemId, String language, String name, String description,
                                               String exampleMeaning) {
        TrendItemTranslation translation = new TrendItemTranslation(trendItemId, language, name, description, exampleMeaning);
        translation.machineTranslated = true;
        return translation;
    }

    @NoArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private Integer trendItemId;
        private String language;

        public Key(Integer trendItemId, String language) {
            this.trendItemId = trendItemId;
            this.language = language;
        }
    }
}
