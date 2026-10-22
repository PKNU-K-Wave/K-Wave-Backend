package com.init.kwave.video.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ImageUrlsTest {

    @Test
    void 원본_포스터_주소를_w342_로_바꾼다() {
        assertThat(ImageUrls.posterThumb("https://image.tmdb.org/t/p/original/abc.jpg"))
                .isEqualTo("https://image.tmdb.org/t/p/w342/abc.jpg");
    }

    @Test
    void 원본_배우_사진_주소를_w185_로_바꾼다() {
        assertThat(ImageUrls.profileThumb("https://image.tmdb.org/t/p/original/p.jpg"))
                .isEqualTo("https://image.tmdb.org/t/p/w185/p.jpg");
    }

    @Test
    void 원본_주소가_아니거나_비어_있으면_그대로_둔다() {
        assertThat(ImageUrls.posterThumb("https://example.com/poster.jpg")).isEqualTo("https://example.com/poster.jpg");
        assertThat(ImageUrls.posterThumb(null)).isNull();
    }
}
