package com.init.kwave.video;

import com.init.kwave.video.service.ActorNameNormalizer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// #143: 이름 비교용 정규화 규칙
class ActorNameNormalizerTest {

    @Test
    void 대소문자와_하이픈과_띄어쓰기를_무시한다() {
        assertThat(ActorNameNormalizer.normalize("Choi Woo-shik"))
                .isEqualTo(ActorNameNormalizer.normalize("choi wooshik"))
                .isEqualTo("choiwooshik");
    }

    @Test
    void 한국어_띄어쓰기를_무시한다() {
        assertThat(ActorNameNormalizer.normalize("박 서준")).isEqualTo("박서준");
    }

    @Test
    void 가운뎃점과_점과_작은따옴표를_무시한다() {
        assertThat(ActorNameNormalizer.normalize("パク・ソジュン")).isEqualTo("パクソジュン");
        assertThat(ActorNameNormalizer.normalize("Lee·Jung.jae")).isEqualTo("leejungjae");
        assertThat(ActorNameNormalizer.normalize("O'Brien")).isEqualTo("obrien");
    }

    @Test
    void 전각과_반각_가운뎃점을_같게_본다() {
        assertThat(ActorNameNormalizer.normalize("ＩＵ")).isEqualTo("iu");
        // 반각 가타카나 가운뎃점(U+FF65)과 반각 가타카나
        assertThat(ActorNameNormalizer.normalize("ﾊﾟｸ･ｿｼﾞｭﾝ")).isEqualTo(ActorNameNormalizer.normalize("パク・ソジュン"));
    }

    @Test
    void 비었거나_null_이면_빈_문자열이다() {
        assertThat(ActorNameNormalizer.normalize(null)).isEmpty();
        assertThat(ActorNameNormalizer.normalize("  ")).isEmpty();
        assertThat(ActorNameNormalizer.normalize("-·")).isEmpty();
    }
}
