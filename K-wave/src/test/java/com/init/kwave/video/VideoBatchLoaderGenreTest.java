package com.init.kwave.video;

import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.video.entity.GenreCode;
import com.init.kwave.video.repository.GenreCodeRepository;
import com.init.kwave.video.repository.GenreNameCodeRow;
import com.init.kwave.video.repository.GenreRepository;
import com.init.kwave.video.service.VideoBatchLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VideoBatchLoaderGenreTest {

    private final GenreRepository genreRepository = mock(GenreRepository.class);
    private final GenreCodeRepository genreCodeRepository = mock(GenreCodeRepository.class);
    private final VideoBatchLoader loader =
            new VideoBatchLoader(mock(ContentTranslationRepository.class), genreRepository, genreCodeRepository);

    @BeforeEach
    void setUp() {
        // 목 안에서 목을 만들며 스텁하면 Mockito 가 막으므로 행을 먼저 만든다
        List<GenreRepository.ContentGenre> genres = List.of(contentGenre(1, "SF/판타지"), contentGenre(1, "드라마"),
                contentGenre(1, "판타지"), contentGenre(1, "코드없는장르"));
        List<GenreCode> codes = List.of(code("DRAMA", "드라마", "Drama", "ドラマ", "剧情"),
                code("FANTASY", "판타지", "Fantasy", "ファンタジー", "奇幻"),
                code("SF", "SF", "Sci-Fi", "SF", "科幻"));
        // 공통 코드 표시 순서(sort_order)대로 온다
        List<GenreNameCodeRow> mappings = List.of(row("드라마", "DRAMA"), row("SF/판타지", "FANTASY"),
                row("판타지", "FANTASY"), row("SF/판타지", "SF"));
        when(genreRepository.findAllByContentIdIn(List.of(1))).thenReturn(genres);
        when(genreCodeRepository.findAll()).thenReturn(codes);
        when(genreCodeRepository.findGenreNameCodes()).thenReturn(mappings);
    }

    @Test
    void 한국어가_아니면_공통_장르_코드의_요청_언어_이름으로_바꾸고_중복은_하나로_합친다() {
        assertThat(loader.genres(List.of(1), "en").get(1)).containsExactly("Fantasy", "Sci-Fi", "Drama", "코드없는장르");
        assertThat(loader.genres(List.of(1), "zh").get(1)).containsExactly("奇幻", "科幻", "剧情", "코드없는장르");
    }

    @Test
    void 한국어_요청은_원본_장르_이름_그대로다() {
        assertThat(loader.genres(List.of(1), "ko").get(1)).containsExactly("SF/판타지", "드라마", "판타지", "코드없는장르");
        verify(genreCodeRepository, never()).findGenreNameCodes();
    }

    @Test
    void 영상이_없으면_빈_결과다() {
        assertThat(loader.genres(List.of(), "en")).isEmpty();
    }

    private static GenreRepository.ContentGenre contentGenre(int contentId, String name) {
        GenreRepository.ContentGenre row = mock(GenreRepository.ContentGenre.class);
        when(row.getContentId()).thenReturn(contentId);
        when(row.getGenreName()).thenReturn(name);
        return row;
    }

    private static GenreNameCodeRow row(String genreName, String code) {
        GenreNameCodeRow row = mock(GenreNameCodeRow.class);
        when(row.getGenreName()).thenReturn(genreName);
        when(row.getCode()).thenReturn(code);
        return row;
    }

    private static GenreCode code(String code, String ko, String en, String ja, String zh) {
        GenreCode genreCode = mock(GenreCode.class);
        when(genreCode.getCode()).thenReturn(code);
        Map.of("ko", ko, "en", en, "ja", ja, "zh", zh)
                .forEach((language, name) -> when(genreCode.nameFor(language)).thenReturn(name));
        return genreCode;
    }
}
