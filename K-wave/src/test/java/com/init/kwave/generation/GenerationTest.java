package com.init.kwave.generation;

import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.generation.controller.GenerationController;
import com.init.kwave.generation.dto.GenerationResponse;
import com.init.kwave.generation.service.GenerationService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GenerationTest {

    @Test
    void 세대_기간은_빈틈없이_이어지고_5세대만_진행_중이다() {
        Generation[] generations = Generation.values();
        for (int i = 1; i < generations.length; i++) {
            assertThat(generations[i].startYear()).isEqualTo(generations[i - 1].endYear() + 1);
        }
        assertThat(generations).extracting(Generation::code)
                .containsExactly("1세대", "2세대", "3세대", "4세대", "5세대");
        assertThat(Generation.SECOND.period()).isEqualTo("2004~2011");
        assertThat(Generation.FIFTH.endYear()).isNull();
        assertThat(Generation.FIFTH.period()).isEqualTo("2023~");
    }

    @Test
    void 모든_세대에_4개_언어_소개가_있다() {
        for (Generation generation : Generation.values()) {
            for (String language : List.of("ko", "en", "ja", "zh")) {
                assertThat(generation.description(language)).as(generation + " " + language).isNotBlank();
            }
            assertThat(generation.description("en")).isNotEqualTo(generation.description("ko"));
        }
    }

    @Test
    void 세대_이름은_요청_언어로_보여_주고_모르는_값은_저장값_그대로다() {
        assertThat(List.of("1세대", "2세대", "3세대", "4세대", "5세대"))
                .extracting(code -> Generation.displayName(code, "en"))
                .containsExactly("1st Gen", "2nd Gen", "3rd Gen", "4th Gen", "5th Gen");
        assertThat(Generation.displayName("4세대", "ja")).isEqualTo("第4世代");
        assertThat(Generation.displayName("4세대", "zh")).isEqualTo("第四代");
        assertThat(Generation.displayName("4세대", "ko")).isEqualTo("4세대");
        assertThat(Generation.displayName("6세대", "en")).isEqualTo("6세대");
        assertThat(Generation.displayName(null, "en")).isNull();
    }

    @Test
    void 세대_카드는_시대순이고_아티스트_수와_대표_아티스트를_담는다() {
        ArtistService artistService = mock(ArtistService.class);
        when(artistService.getPopularArtistsOfGeneration(anyString(), eq(3), eq("ja")))
                .thenReturn(Page.empty(PageRequest.of(0, 3)));
        when(artistService.getPopularArtistsOfGeneration(eq("3세대"), eq(3), eq("ja")))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 3), 24));

        List<GenerationResponse> cards = new GenerationService(artistService).getGenerations(3, "ja");

        assertThat(cards).extracting(GenerationResponse::generation)
                .containsExactly("1세대", "2세대", "3세대", "4세대", "5세대");
        assertThat(cards.get(2).artistCount()).isEqualTo(24);
        assertThat(cards.get(2).description()).isEqualTo(Generation.THIRD.description("ja"));
        assertThat(cards.get(2).generationName()).isEqualTo("第3世代");
        assertThat(cards.get(0).artistCount()).isZero();
    }

    @Test
    void 컨트롤러는_lang_기본값_en_limit_상한_20_1_미만은_거절() {
        GenerationService generationService = mock(GenerationService.class);
        GenerationController controller = new GenerationController(generationService);

        controller.getGenerations(5, null);
        controller.getGenerations(100, "ZH");

        verify(generationService).getGenerations(5, "en");
        verify(generationService).getGenerations(20, "zh");
        assertThatThrownBy(() -> controller.getGenerations(0, "en"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("limit");
    }
}
