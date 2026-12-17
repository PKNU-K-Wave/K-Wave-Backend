package com.init.kwave.song;

import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.song.controller.SongV1Controller;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongOstRepository;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.song.service.SongService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SongListQueryTest {

    private final SongService songService = mock(SongService.class);
    private final SongV1Controller controller = new SongV1Controller(songService);

    @Test
    void popularity_정렬은_청취자_수_내림차순이_기본이고_같은_값은_songId_로_고정한다() {
        controller.getSongs(0, 20, "Popularity", null, null, null, false, "en");

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(songService).getSongs(captor.capture(), isNull(), isNull(), eq(false), eq("en"));
        assertThat(captor.getValue().getSort())
                .containsExactly(Sort.Order.desc("lastfmListeners"), Sort.Order.asc("songId"));
    }

    @Test
    void genre_는_대소문자를_무시하고_대표_장르_저장값으로_바꾼다() {
        controller.getSongs(0, 20, null, null, "hip-HOP", null, false, "en");
        controller.getSongs(0, 20, null, null, " r&b ", null, false, "en");

        verify(songService).getSongs(any(Pageable.class), eq("Hip-Hop"), isNull(), eq(false), eq("en"));
        verify(songService).getSongs(any(Pageable.class), eq("R&B"), isNull(), eq(false), eq("en"));
    }

    @Test
    void 빈_genre_는_전체_조회() {
        controller.getSongs(0, 20, null, null, " ", null, false, "en");

        verify(songService).getSongs(any(Pageable.class), isNull(), isNull(), eq(false), eq("en"));
    }

    @Test
    void 모르는_genre_와_sort_는_거절한다() {
        assertThatThrownBy(() -> controller.getSongs(0, 20, null, null, "K-Pop", null, false, "en"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("genre");
        assertThatThrownBy(() -> controller.getSongs(0, 20, "listeners", null, null, null, false, "en"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("popularity");
    }

    @Test
    void mood_는_대소문자를_무시하고_대표_분위기_저장값으로_바꾼다() {
        controller.getSongs(0, 20, null, null, null, "HAPPY", false, "en");
        controller.getSongs(0, 20, null, null, null, " Romantic ", false, "en");

        verify(songService).getSongs(any(Pageable.class), isNull(), eq("happy"), eq(false), eq("en"));
        verify(songService).getSongs(any(Pageable.class), isNull(), eq("romantic"), eq(false), eq("en"));
    }

    @Test
    void 빈_mood_는_전체_조회() {
        controller.getSongs(0, 20, null, null, null, " ", false, "en");

        verify(songService).getSongs(any(Pageable.class), isNull(), isNull(), eq(false), eq("en"));
    }

    @Test
    void genre_와_mood_를_함께_보내면_둘_다_넘긴다() {
        controller.getSongs(0, 20, null, null, "ballad", "sad", false, "en");

        verify(songService).getSongs(any(Pageable.class), eq("Ballad"), eq("sad"), eq(false), eq("en"));
    }

    @Test
    void 모르는_mood_는_거절한다() {
        assertThatThrownBy(() -> controller.getSongs(0, 20, null, null, null, "angry", false, "en"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mood");
    }

    @Test
    void 인기순이면_정렬은_Specification_이_붙이고_페이지만_넘긴다() {
        SongRepository repository = repository();
        Pageable pageable = PageRequest.of(3, 12, Sort.by(Sort.Order.asc("lastfmListeners"), Sort.Order.asc("songId")));

        new SongService(repository, mock(TranslatedTitleLoader.class), mock(SongOstRepository.class)).getSongs(pageable, "Ballad", null, "en");

        Pageable passed = capturePageable(repository);
        assertThat(passed.getSort().isUnsorted()).isTrue();
        assertThat(passed.getPageNumber()).isEqualTo(3);
        assertThat(passed.getPageSize()).isEqualTo(12);
    }

    @Test
    void 인기순이_아니면_받은_정렬을_그대로_넘긴다() {
        SongRepository repository = repository();
        Pageable pageable = PageRequest.of(0, 20, Sort.by(Sort.Order.desc("releaseDate"), Sort.Order.asc("songId")));

        new SongService(repository, mock(TranslatedTitleLoader.class), mock(SongOstRepository.class)).getSongs(pageable, null, null, "en");

        assertThat(capturePageable(repository).getSort()).isEqualTo(pageable.getSort());
    }

    @Test
    void 연도별_인기곡은_첫_페이지_limit_곡만_가져오고_정렬은_Specification_이_붙인다() {
        SongRepository repository = repository();

        new SongService(repository, mock(TranslatedTitleLoader.class), mock(SongOstRepository.class)).getPopularSongsOfYear(2016, 10, "en");

        Pageable passed = capturePageable(repository);
        assertThat(passed.getPageNumber()).isZero();
        assertThat(passed.getPageSize()).isEqualTo(10);
        assertThat(passed.getSort().isUnsorted()).isTrue();
    }

    @SuppressWarnings("unchecked")
    private static SongRepository repository() {
        SongRepository repository = mock(SongRepository.class);
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.<Song>empty());
        return repository;
    }

    @SuppressWarnings("unchecked")
    private static Pageable capturePageable(SongRepository repository) {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findAll(any(Specification.class), captor.capture());
        return captor.getValue();
    }
}
