package com.init.kwave.video;

import com.init.kwave.video.dto.GenreResponse;
import com.init.kwave.video.entity.GenreCode;
import com.init.kwave.video.repository.GenreCodeRepository;
import com.init.kwave.video.repository.GenreCountRow;
import com.init.kwave.video.service.GenreService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GenreServiceTest {

    @Mock
    private GenreCodeRepository genreCodeRepository;

    @InjectMocks
    private GenreService genreService;

    @Test
    void 공통_코드는_연결된_원본_이름들로_풀고_대소문자를_무시한다() {
        when(genreCodeRepository.existsById("ACTION")).thenReturn(true);
        when(genreCodeRepository.findGenreNamesByCodes(List.of("ACTION"))).thenReturn(List.of("액션", "액션/모험"));

        Set<String> names = genreService.resolveGenreNames(List.of("action"));

        assertThat(names).containsExactlyInAnyOrder("액션", "액션/모험");
    }

    @Test
    void 어느_언어의_장르_이름이든_공통_코드로_알아듣는다() {
        when(genreCodeRepository.existsById("ROMANCE")).thenReturn(true);
        when(genreCodeRepository.existsById("액션")).thenReturn(false);
        when(genreCodeRepository.findCodesByAnyName("액션")).thenReturn(List.of("ACTION"));
        when(genreCodeRepository.findGenreNamesByCodes(List.of("ROMANCE", "ACTION")))
                .thenReturn(List.of("로맨스", "액션", "액션/모험"));

        Set<String> names = genreService.resolveGenreNames(List.of("Romance", "액션"));

        assertThat(names).containsExactlyInAnyOrder("로맨스", "액션", "액션/모험");
    }

    @Test
    void 코드도_장르_이름도_아니면_원본_이름으로_그대로_쓴다() {
        lenient().when(genreCodeRepository.existsById(anyString())).thenReturn(false);
        lenient().when(genreCodeRepository.findCodesByAnyName(anyString())).thenReturn(List.of());

        Set<String> names = genreService.resolveGenreNames(List.of("액션/모험"));

        assertThat(names).containsExactly("액션/모험");
        verify(genreCodeRepository, never()).findGenreNamesByCodes(org.mockito.ArgumentMatchers.anyCollection());
    }

    @Test
    void 장르_목록은_영상이_있는_코드만_표시_순서대로_요청_언어_이름으로() {
        GenreCode romance = code("ROMANCE", 3, "로맨스", "Romance");
        GenreCode drama = code("DRAMA", 1, "드라마", "Drama");
        GenreCode western = code("WESTERN", 21, "서부", "Western");
        GenreCountRow romanceCount = count("ROMANCE", 20L);
        GenreCountRow dramaCount = count("DRAMA", 890L);
        when(genreCodeRepository.findAll()).thenReturn(List.of(romance, western, drama));
        when(genreCodeRepository.countVideosByCode("DRAMA")).thenReturn(List.of(romanceCount, dramaCount));

        List<GenreResponse> genres = genreService.listGenres("DRAMA", "en");

        assertThat(genres).containsExactly(new GenreResponse("DRAMA", "Drama", 890), new GenreResponse("ROMANCE", "Romance", 20));
    }

    private GenreCode code(String code, int sortOrder, String ko, String en) {
        GenreCode genreCode = mock(GenreCode.class);
        lenient().when(genreCode.getCode()).thenReturn(code);
        lenient().when(genreCode.getSortOrder()).thenReturn(sortOrder);
        lenient().when(genreCode.nameFor("en")).thenReturn(en);
        lenient().when(genreCode.nameFor("ko")).thenReturn(ko);
        return genreCode;
    }

    private GenreCountRow count(String code, long value) {
        GenreCountRow row = mock(GenreCountRow.class);
        when(row.getCode()).thenReturn(code);
        when(row.getCount()).thenReturn(value);
        return row;
    }
}
