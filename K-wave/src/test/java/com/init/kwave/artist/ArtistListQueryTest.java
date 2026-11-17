package com.init.kwave.artist;

import com.init.kwave.artist.controller.ArtistV1Controller;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.artist.repository.ArtistTranslationRepository;
import com.init.kwave.artist.repository.MemberRepository;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.song.repository.SongRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ArtistListQueryTest {

    @Test
    void popularity_정렬을_받으면_청취자_수_기준으로_정렬한다() {
        ArtistService artistService = mock(ArtistService.class);

        new ArtistV1Controller(artistService).getArtists(0, 20, "POPULARITY", "asc", null, null, "en");

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(artistService).getArtists(captor.capture(), org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.isNull(), eq("en"));
        assertThat(captor.getValue().getSort())
                .containsExactly(Sort.Order.asc("lastfmListeners"), Sort.Order.asc("artistId"));
    }

    @Test
    void 인기순이면_정렬은_Specification_이_붙이고_페이지만_넘긴다() {
        ArtistRepository repository = repository();
        Pageable pageable = PageRequest.of(2, 30, Sort.by(Sort.Order.desc("lastfmListeners"), Sort.Order.asc("artistId")));

        service(repository).getArtists(pageable, "en");

        Pageable passed = capturePageable(repository);
        assertThat(passed.getSort().isUnsorted()).isTrue();
        assertThat(passed.getPageNumber()).isEqualTo(2);
        assertThat(passed.getPageSize()).isEqualTo(30);
    }

    @Test
    void 인기순이_아니면_받은_정렬을_그대로_넘긴다() {
        ArtistRepository repository = repository();
        Pageable pageable = PageRequest.of(0, 20, Sort.by(Sort.Order.desc("debutYear"), Sort.Order.asc("artistId")));

        service(repository).getArtists(pageable, "en");

        assertThat(capturePageable(repository).getSort()).isEqualTo(pageable.getSort());
    }

    private static ArtistService service(ArtistRepository repository) {
        return new ArtistService(repository, mock(MemberRepository.class), mock(SongRepository.class),
                mock(ArtistTranslationRepository.class), mock(TranslatedTitleLoader.class));
    }

    @SuppressWarnings("unchecked")
    private static ArtistRepository repository() {
        ArtistRepository repository = mock(ArtistRepository.class);
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.<Artist>empty());
        return repository;
    }

    @SuppressWarnings("unchecked")
    private static Pageable capturePageable(ArtistRepository repository) {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findAll(any(Specification.class), captor.capture());
        return captor.getValue();
    }
}
