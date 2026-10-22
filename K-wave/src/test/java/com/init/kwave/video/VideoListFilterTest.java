package com.init.kwave.video;

import com.init.kwave.video.dto.VideoListFilter;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VideoListFilterTest {

    @Test
    void 조건이_모두_비어_있어도_만들_수_있다() {
        VideoListFilter filter = new VideoListFilter(null, null, null, null, null, null, null);

        assertThat(filter.yearFrom()).isNull();
        assertThat(filter.yearTo()).isNull();
    }

    @Test
    void 한쪽_연도만_있어도_만들_수_있다() {
        assertThat(new VideoListFilter(null, null, 2010, null, null, null, null).yearFrom()).isEqualTo(2010);
        assertThat(new VideoListFilter(null, null, null, 2019, null, null, null).yearTo()).isEqualTo(2019);
    }

    @Test
    void 시작_연도와_끝_연도가_같으면_허용한다() {
        assertThat(new VideoListFilter("MOVIE", List.of("스릴러"), 2020, 2020, null, null, null).yearFrom()).isEqualTo(2020);
    }

    @Test
    void 시작_연도가_끝_연도보다_크면_거절한다() {
        assertThatThrownBy(() -> new VideoListFilter(null, null, 2020, 2010, null, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("yearFrom");
    }

    @Test
    void 허용_범위를_벗어난_연도는_거절한다() {
        assertThatThrownBy(() -> new VideoListFilter(null, null, 1899, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VideoListFilter(null, null, null, 2101, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 최소_투표_수가_음수면_거절한다() {
        assertThatThrownBy(() -> new VideoListFilter(null, null, null, null, -1, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("minVoteCount");
    }

    @Test
    void 장르는_빈_값을_빼고_앞뒤_공백을_지운다() {
        VideoListFilter filter = new VideoListFilter(null, java.util.Arrays.asList(" ROMANCE ", "", null, "코미디"), null, null, null, null, null);

        assertThat(filter.genres()).containsExactly("ROMANCE", "코미디");
        assertThat(new VideoListFilter(null, null, null, null, null, null, null).genres()).isEmpty();
    }

    @Test
    void 제외_장르도_빈_값을_빼고_비어_있으면_빈_목록이다() {
        VideoListFilter filter = new VideoListFilter(null, null, null, null, null, null, java.util.Arrays.asList(" DOCUMENTARY ", ""));

        assertThat(filter.excludeGenres()).containsExactly("DOCUMENTARY");
        assertThat(new VideoListFilter(null, null, null, null, null, null, null).excludeGenres()).isEmpty();
    }
}
