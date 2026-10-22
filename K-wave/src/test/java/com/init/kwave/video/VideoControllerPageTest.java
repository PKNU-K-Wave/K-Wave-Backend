package com.init.kwave.video;

import com.init.kwave.video.controller.VideoController;
import com.init.kwave.video.service.VideoService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class VideoControllerPageTest {

    @Mock
    private VideoService videoService;

    @InjectMocks
    private VideoController videoController;

    @Test
    void 음수_page_는_거절한다() {
        assertThatThrownBy(() -> list(-1, 20))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("page");
    }

    @Test
    void page_곱하기_size_가_상한을_넘으면_거절한다() {
        assertThatThrownBy(() -> list(201, 50))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("10000");
        assertThatThrownBy(() -> list(Integer.MAX_VALUE, 20))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 상한과_같은_위치까지는_허용한다() {
        assertThatCode(() -> list(200, 50)).doesNotThrowAnyException();
    }

    private void list(int page, int size) {
        videoController.getVideos(null, null, null, null, null, "en", page, size, "voteAverage", null);
    }
}
