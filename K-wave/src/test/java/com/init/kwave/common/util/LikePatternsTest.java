package com.init.kwave.common.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LikePatternsTest {

    @Test
    void 퍼센트와_밑줄은_글자_그대로_비교되게_이스케이프한다() {
        assertThat(LikePatterns.escape("%")).isEqualTo("\\%");
        assertThat(LikePatterns.escape("_")).isEqualTo("\\_");
        assertThat(LikePatterns.escape("100%_진심")).isEqualTo("100\\%\\_진심");
    }

    @Test
    void 역슬래시는_먼저_두_번으로_바꿔_이스케이프_문자로_오인되지_않게_한다() {
        assertThat(LikePatterns.escape("a\\%")).isEqualTo("a\\\\\\%");
    }

    @Test
    void 특수문자가_없으면_그대로_둔다() {
        assertThat(LikePatterns.escape("신화")).isEqualTo("신화");
        assertThat(LikePatterns.escape("")).isEmpty();
    }

    @Test
    void null은_null로_돌려준다() {
        assertThat(LikePatterns.escape(null)).isNull();
    }
}
