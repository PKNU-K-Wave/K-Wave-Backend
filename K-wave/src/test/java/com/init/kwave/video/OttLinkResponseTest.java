package com.init.kwave.video;

import com.init.kwave.video.dto.OttLinkResponse;
import com.init.kwave.video.entity.VideoOttLink;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// #153: 작품 상세의 OTT 바로가기 응답 변환
class OttLinkResponseTest {

    @Test
    void 엔티티의_OTT_이름과_주소를_그대로_옮긴다() {
        OttLinkResponse response = OttLinkResponse.from(
                new VideoOttLink(1, "netflix", "https://www.netflix.com/title/81040344"));

        assertThat(response).isEqualTo(new OttLinkResponse("netflix", "https://www.netflix.com/title/81040344"));
    }
}
