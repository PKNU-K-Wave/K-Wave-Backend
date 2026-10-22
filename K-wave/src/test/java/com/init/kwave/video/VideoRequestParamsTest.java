package com.init.kwave.video;

import com.init.kwave.video.controller.VideoRequestParams;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VideoRequestParamsTest {

    @Test
    void type_은_대소문자를_가리지_않고_비어_있으면_전체다() {
        assertThat(VideoRequestParams.type("movie")).isEqualTo("MOVIE");
        assertThat(VideoRequestParams.type(" Drama ")).isEqualTo("DRAMA");
        assertThat(VideoRequestParams.type("")).isNull();
        assertThat(VideoRequestParams.type(null)).isNull();
    }

    @Test
    void 허용하지_않는_type_은_거절한다() {
        assertThatThrownBy(() -> VideoRequestParams.type("MOVIES")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VideoRequestParams.type("SONG")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void lang_은_소문자로_맞추고_비어_있으면_기본_언어다() {
        assertThat(VideoRequestParams.language("EN")).isEqualTo("en");
        assertThat(VideoRequestParams.language("ko")).isEqualTo("ko");
        assertThat(VideoRequestParams.language("")).isEqualTo("en");
        assertThat(VideoRequestParams.language(null)).isEqualTo("en");
    }

    @Test
    void 허용하지_않는_lang_은_거절한다() {
        assertThatThrownBy(() -> VideoRequestParams.language("fr")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 정렬_기본값은_평점_내림차순이고_contentId_로_순서를_고정한다() {
        Sort sort = VideoRequestParams.sort(null, null);

        assertThat(sort.getOrderFor("voteAverage").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(sort.getOrderFor("contentId")).isNotNull();
    }

    @Test
    void direction_asc_로_오래된_순을_만들_수_있다() {
        Sort sort = VideoRequestParams.sort("releaseDate", "ASC");

        assertThat(sort.getOrderFor("releaseDate").getDirection()).isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void 허용하지_않는_sort_나_direction_은_거절한다() {
        assertThatThrownBy(() -> VideoRequestParams.sort("title", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VideoRequestParams.sort("releaseDate,asc", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VideoRequestParams.sort("voteCount", "up")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sort_는_대소문자를_가리지_않는다() {
        assertThat(VideoRequestParams.sort("VOTEAVERAGE", null).getOrderFor("voteAverage")).isNotNull();
        assertThat(VideoRequestParams.sort("releasedate", "asc").getOrderFor("releaseDate").isAscending()).isTrue();
    }
}
