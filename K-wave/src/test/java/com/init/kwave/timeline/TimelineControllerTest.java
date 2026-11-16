package com.init.kwave.timeline;

import com.init.kwave.timeline.controller.TimelineController;
import com.init.kwave.timeline.service.TimelineService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TimelineControllerTest {

    private final TimelineService timelineService = mock(TimelineService.class);
    private final TimelineController controller = new TimelineController(timelineService);

    @Test
    void lang_을_안_보내면_영어_보내면_소문자로_넘긴다() {
        controller.getYear(2016, 10, null);
        controller.getYear(2016, 10, "JA");

        verify(timelineService).getYear(2016, 10, "en");
        verify(timelineService).getYear(2016, 10, "ja");
    }

    @Test
    void limit_는_50_을_넘으면_50_으로_맞춘다() {
        controller.getYear(2016, 100, "en");

        verify(timelineService).getYear(2016, 50, "en");
    }

    @Test
    void 범위_밖_연도와_1_미만_limit_는_거절한다() {
        assertThatThrownBy(() -> controller.getYear(1899, 10, "en"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("year");
        assertThatThrownBy(() -> controller.getYear(2101, 10, "en"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("year");
        assertThatThrownBy(() -> controller.getYear(2016, 0, "en"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("limit");
    }
}
