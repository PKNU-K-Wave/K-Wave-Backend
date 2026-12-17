package com.init.kwave.video;

import com.init.kwave.video.service.TrailerPolicy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// #161: 예고편으로 받아들이는 유튜브 번호·종류·언어 규칙
class TrailerPolicyTest {

    @Test
    void 유튜브_번호_11자와_예고편_티저는_받는다() {
        assertThat(TrailerPolicy.isAllowed("ls6_sLGtcwM", "Trailer", "en")).isTrue();
        assertThat(TrailerPolicy.isAllowed("gER8AUvC8tc", "Teaser", "ko")).isTrue();
        assertThat(TrailerPolicy.isAllowed("gER8AUvC8tc", "Trailer", null)).isTrue();
    }

    @Test
    void 번호_형식이_틀리면_거른다() {
        assertThat(TrailerPolicy.isAllowed("short", "Trailer", "en")).isFalse();
        assertThat(TrailerPolicy.isAllowed("ls6_sLGtcwM1", "Trailer", "en")).isFalse();
        assertThat(TrailerPolicy.isAllowed("<script>xx>", "Trailer", "en")).isFalse();
        assertThat(TrailerPolicy.isAllowed(null, "Trailer", "en")).isFalse();
    }

    @Test
    void 예고편_티저가_아니거나_언어가_길면_거른다() {
        assertThat(TrailerPolicy.isAllowed("ls6_sLGtcwM", "Clip", "en")).isFalse();
        assertThat(TrailerPolicy.isAllowed("ls6_sLGtcwM", null, "en")).isFalse();
        assertThat(TrailerPolicy.isAllowed("ls6_sLGtcwM", "Trailer", "english")).isFalse();
    }

    @Test
    void 영상_이름은_다듬고_300자로_자른다() {
        assertThat(TrailerPolicy.trimName("  Main Trailer ")).isEqualTo("Main Trailer");
        assertThat(TrailerPolicy.trimName(" ")).isNull();
        assertThat(TrailerPolicy.trimName(null)).isNull();
        assertThat(TrailerPolicy.trimName("a".repeat(310))).hasSize(300);
    }
}
