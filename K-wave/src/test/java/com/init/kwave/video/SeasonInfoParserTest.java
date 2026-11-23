package com.init.kwave.video;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.video.dto.SeasonResponse;
import com.init.kwave.video.service.SeasonInfoParser;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SeasonInfoParserTest {

    private final SeasonInfoParser parser = new SeasonInfoParser(new ObjectMapper());

    @Test
    void 시즌정보_JSON을_시즌_목록으로_변환한다() {
        String json = "[{\"no\": 1, \"name\": \"시즌 1\", \"eps\": 8, \"air\": \"2023-06-09\"},"
                + " {\"no\": 2, \"name\": \"시즌 2\", \"eps\": 7, \"air\": \"2026-04-03\"}]";

        List<SeasonResponse> seasons = parser.parse(json, "ko");

        assertThat(seasons).hasSize(2);
        assertThat(seasons.get(0)).isEqualTo(new SeasonResponse(1, null, 8, LocalDate.of(2023, 6, 9)));
        assertThat(seasons.get(1).episodes()).isEqualTo(7);
    }

    @Test
    void 리미티드_시리즈는_요청_언어로_바꾸고_작품_고유_시즌_이름은_원문_그대로다() {
        String json = "[{\"no\": 1, \"name\": \"리미티드 시리즈\", \"eps\": 6},"
                + " {\"no\": 2, \"name\": \"보이스 시즌 2: 혐오의 시대\", \"eps\": 12}]";

        assertThat(parser.parse(json, "en")).extracting(SeasonResponse::name)
                .containsExactly("Limited Series", "보이스 시즌 2: 혐오의 시대");
        assertThat(parser.parse(json, "ja").get(0).name()).isEqualTo("リミテッドシリーズ");
        assertThat(parser.parse(json, "zh").get(0).name()).isEqualTo("限定剧");
        assertThat(parser.parse(json, "ko").get(0).name()).isEqualTo("리미티드 시리즈");
    }

    @Test
    void 값이_없으면_빈_목록을_돌려준다() {
        assertThat(parser.parse(null, "ko")).isEmpty();
        assertThat(parser.parse("  ", "ko")).isEmpty();
    }

    @Test
    void 깨진_JSON이면_빈_목록을_돌려준다() {
        assertThat(parser.parse("[{\"no\": 1", "ko")).isEmpty();
    }

    @Test
    void 배열이_아니면_빈_목록을_돌려준다() {
        assertThat(parser.parse("{\"no\": 1}", "ko")).isEmpty();
    }

    @Test
    void 방영일이_없거나_형식이_틀리면_방영일만_비운다() {
        String json = "[{\"no\": 1, \"name\": \"시즌 1\", \"eps\": 8, \"air\": \"미정\"}, {\"no\": 2, \"eps\": 6}]";

        List<SeasonResponse> seasons = parser.parse(json, "ko");

        assertThat(seasons).hasSize(2);
        assertThat(seasons.get(0).airDate()).isNull();
        assertThat(seasons.get(1).name()).isNull();
        assertThat(seasons.get(1).episodes()).isEqualTo(6);
    }

    @Test
    void 번호뿐인_시즌_이름은_비우고_특별한_이름은_남긴다() {
        String json = "[{\"no\": 1, \"name\": \"Season 1\", \"eps\": 8},"
                + " {\"no\": 2, \"name\": \"시즌2\", \"eps\": 8},"
                + " {\"no\": 3, \"name\": \"Class 1\", \"eps\": 8},"
                + " {\"no\": 4, \"name\": \"리미티드 시리즈\", \"eps\": 8}]";

        List<SeasonResponse> seasons = parser.parse(json, "ko");

        assertThat(seasons).extracting(SeasonResponse::name)
                .containsExactly(null, null, "Class 1", "리미티드 시리즈");
    }
}
