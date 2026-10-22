package com.init.kwave.video.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TextSummaryTest {

    @Test
    void 짧은_글은_그대로_둔다() {
        assertThat(TextSummary.shorten("  짧은 줄거리  ", 120)).isEqualTo("짧은 줄거리");
    }

    @Test
    void 긴_글은_정해진_글자_수까지_자르고_말줄임표를_붙인다() {
        String summary = TextSummary.shorten("가".repeat(200), 120);

        assertThat(summary).hasSize(121).endsWith("…");
        assertThat(summary).startsWith("가".repeat(120));
    }

    @Test
    void 자른_끝의_공백은_지운다() {
        assertThat(TextSummary.shorten("가나다 라마바", 4)).isEqualTo("가나다…");
    }

    @Test
    void 이모지처럼_두_칸짜리_문자를_반으로_자르지_않는다() {
        String summary = TextSummary.shorten("😀😀😀", 2);

        assertThat(summary).isEqualTo("😀😀…");
    }

    @Test
    void 값이_없으면_null() {
        assertThat(TextSummary.shorten(null, 120)).isNull();
    }

    @Test
    void 줄바꿈과_연속_공백을_공백_하나로_합친다() {
        assertThat(TextSummary.shorten("첫 줄\n\n둘째 줄\t  끝", 120)).isEqualTo("첫 줄 둘째 줄 끝");
    }
}
