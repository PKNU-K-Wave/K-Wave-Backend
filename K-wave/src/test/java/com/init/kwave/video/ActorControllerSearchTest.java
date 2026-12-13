package com.init.kwave.video;

import com.init.kwave.video.controller.ActorController;
import com.init.kwave.video.service.ActorService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// #143: GET /api/v1/actors?name= 의 lang·size 처리
class ActorControllerSearchTest {

    private final ActorService actorService = mock(ActorService.class);
    private final ActorController controller = new ActorController(actorService);

    @Test
    void lang_이_없으면_en_이고_size_는_10_으로_찾는다() {
        controller.searchActors("최우식", null, 10);

        verify(actorService).searchByName("최우식", "en", 10);
    }

    @Test
    void lang_은_소문자로_맞춰_서비스에_넘긴다() {
        controller.searchActors("최우식", "JA", 5);

        verify(actorService).searchByName("최우식", "ja", 5);
    }

    @Test
    void size_가_20_을_넘으면_20_으로_맞춘다() {
        controller.searchActors("최우식", "en", 1000);

        verify(actorService).searchByName("최우식", "en", 20);
    }

    @Test
    void size_가_1_미만이면_거절한다() {
        assertThatThrownBy(() -> controller.searchActors("최우식", "en", 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("size");
    }

    @Test
    void 허용_밖_lang_은_거절한다() {
        assertThatThrownBy(() -> controller.searchActors("최우식", "fr", 10))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void name_이_없어도_예외_없이_서비스에_넘긴다() {
        when(actorService.searchByName(null, "en", 10)).thenReturn(java.util.List.of());

        assertThat(controller.searchActors(null, null, 10).getBody().data()).isEmpty();
    }
}
