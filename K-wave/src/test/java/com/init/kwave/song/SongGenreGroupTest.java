package com.init.kwave.song;

import com.init.kwave.song.service.SongGenreGroup;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SongGenreGroupTest {

    @Test
    void 한국_미국_스토어_장르를_대표_장르로_묶는다() {
        assertThat(List.of("팝", "Pop", "틴 팝", "Mandopop")).allMatch(genre -> SongGenreGroup.of(genre) == SongGenreGroup.POP);
        assertThat(List.of("힙합/랩", "힙합", "한국 힙합", "Hip-Hop", "Hip-Hop/Rap", "Rap"))
                .allMatch(genre -> SongGenreGroup.of(genre) == SongGenreGroup.HIP_HOP);
        assertThat(List.of("R&B/소울", "R&B/Soul")).allMatch(genre -> SongGenreGroup.of(genre) == SongGenreGroup.R_AND_B);
        assertThat(List.of("OST", "TV OST", "Soundtrack", "오리지널 스코어"))
                .allMatch(genre -> SongGenreGroup.of(genre) == SongGenreGroup.OST);
    }

    @Test
    void K_Pop은_프론트_고정_태그와_같은_K_POP으로_보여_준다() {
        for (String language : List.of("ko", "en", "ja", "zh")) {
            assertThat(SongGenreGroup.displayName("K-Pop", language)).isEqualTo("K-POP");
        }
    }

    @Test
    void 대표_장르_이름은_요청_언어로_보여_준다() {
        assertThat(SongGenreGroup.displayName("Pop", "ko")).isEqualTo("팝");
        assertThat(SongGenreGroup.displayName("팝", "en")).isEqualTo("Pop");
        assertThat(SongGenreGroup.displayName("댄스", "ja")).isEqualTo("ダンス");
        assertThat(SongGenreGroup.displayName("힙합/랩", "zh")).isEqualTo("嘻哈");
    }

    @Test
    void 모르는_장르는_기타이고_비었으면_null이다() {
        assertThat(SongGenreGroup.displayName("재즈", "en")).isEqualTo("Other");
        assertThat(SongGenreGroup.displayName("새로운 장르", "ko")).isEqualTo("기타");
        assertThat(SongGenreGroup.displayName(" k-pop ", "en")).isEqualTo("K-POP");
        assertThat(SongGenreGroup.displayName(null, "en")).isNull();
        assertThat(SongGenreGroup.displayName(" ", "en")).isNull();
    }
}
