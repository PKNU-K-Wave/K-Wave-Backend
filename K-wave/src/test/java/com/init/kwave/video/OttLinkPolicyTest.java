package com.init.kwave.video;

import com.init.kwave.video.service.OttLinkPolicy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// #151: OTT 바로가기로 받아들이는 OTT·주소 규칙
class OttLinkPolicyTest {

    @Test
    void 넷플릭스와_디즈니플러스_공식_주소는_받는다() {
        assertThat(OttLinkPolicy.isAllowed("netflix", "https://www.netflix.com/title/81040344")).isTrue();
        assertThat(OttLinkPolicy.isAllowed("disney", "https://www.disneyplus.com/movies/wd/yubu")).isTrue();
        assertThat(OttLinkPolicy.isAllowed("disney", "https://www.disneyplus.com/series/wp/abc")).isTrue();
    }

    @Test
    void 허용_목록에_없는_OTT_는_거른다() {
        assertThat(OttLinkPolicy.isAllowed("tving", "https://www.tving.com/contents/1")).isFalse();
        assertThat(OttLinkPolicy.isAllowed(null, "https://www.netflix.com/title/1")).isFalse();
        assertThat(OttLinkPolicy.isAllowed("Netflix", "https://www.netflix.com/title/1")).isFalse();
    }

    @Test
    void 공식_주소가_아니거나_위험한_주소는_거른다() {
        assertThat(OttLinkPolicy.isAllowed("netflix", "javascript:alert(1)")).isFalse();
        assertThat(OttLinkPolicy.isAllowed("disney", "https://evil.example/www.disneyplus.com/")).isFalse();
        assertThat(OttLinkPolicy.isAllowed("netflix", "http://www.netflix.com/title/1")).isFalse();
        assertThat(OttLinkPolicy.isAllowed("netflix", "https://www.disneyplus.com/movies/wd/1")).isFalse();
    }

    @Test
    void 작품_ID_가_없거나_공백이_있거나_너무_긴_주소는_거른다() {
        assertThat(OttLinkPolicy.isAllowed("netflix", "https://www.netflix.com/title/")).isFalse();
        assertThat(OttLinkPolicy.isAllowed("netflix", "https://www.netflix.com/title/1 2")).isFalse();
        assertThat(OttLinkPolicy.isAllowed("netflix", "https://www.netflix.com/title/" + "1".repeat(500))).isFalse();
        assertThat(OttLinkPolicy.isAllowed("netflix", null)).isFalse();
    }
}
