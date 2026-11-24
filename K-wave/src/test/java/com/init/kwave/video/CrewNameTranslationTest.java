package com.init.kwave.video;

import com.init.kwave.content.entity.Content;
import com.init.kwave.video.dto.CastOrderFillResult;
import com.init.kwave.video.dto.NameTranslationImportResult;
import com.init.kwave.video.entity.CharacterNameTranslation;
import com.init.kwave.video.entity.DirectorTranslation;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.CharacterNameTranslationRepository;
import com.init.kwave.video.repository.DirectorTranslationRepository;
import com.init.kwave.video.repository.VideoActorRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.CharacterNameLoader;
import com.init.kwave.video.service.CrewNameTranslationCsvImportService;
import com.init.kwave.video.service.DirectorNameLoader;
import com.init.kwave.video.service.VideoCastOrderFillService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// #116: 감독 이름 번역·배역 이름 영문 표기의 적재와 조회
class CrewNameTranslationTest {

    @TempDir
    Path tempDir;

    private final DirectorTranslationRepository directorRepository = mock(DirectorTranslationRepository.class);
    private final CharacterNameTranslationRepository characterRepository = mock(CharacterNameTranslationRepository.class);
    private final CrewNameTranslationCsvImportService importService =
            new CrewNameTranslationCsvImportService(directorRepository, characterRepository);

    @Test
    void 감독_이름_번역은_TMDB_인물_ID_로_넣고_있으면_바꾼다() throws IOException {
        DirectorTranslation existing = new DirectorTranslation(1234L, "en", "Hwang Donghyuk", "old");
        when(directorRepository.findAll()).thenReturn(List.of(existing));
        when(directorRepository.save(any(DirectorTranslation.class))).thenAnswer(invocation -> invocation.getArgument(0));

        NameTranslationImportResult result = importService.importDirectorCsv(csv("""
                tmdb_person_id,name_ko,language,name,source
                1234,황동혁,en,Hwang Dong-hyuk,tmdb:en-US
                1234,황동혁,zh,黄东赫,tmdb:zh-TW→간체 변환
                1234,황동혁,ko,황동혁,tmdb
                abc,이상한,en,Weird,tmdb:en-US
                5678,봉준호,ja, ,tmdb:ja-JP
                """));

        assertThat(result).isEqualTo(new NameTranslationImportResult(5, 1, 1, 1, 1, 1));
        assertThat(existing.getName()).isEqualTo("Hwang Dong-hyuk");
        ArgumentCaptor<DirectorTranslation> saved = ArgumentCaptor.forClass(DirectorTranslation.class);
        verify(directorRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("黄东赫");
        assertThat(saved.getValue().getSource()).isEqualTo("tmdb:zh-TW→간체 변환");
    }

    @Test
    void 배역_영문_표기는_공백을_정리한_원문으로_넣고_있으면_바꾼다() throws IOException {
        CharacterNameTranslation existing = new CharacterNameTranslation("본인", "Himself", "gemini");
        when(characterRepository.findAll()).thenReturn(List.of(existing));
        when(characterRepository.save(any(CharacterNameTranslation.class))).thenAnswer(invocation -> invocation.getArgument(0));

        NameTranslationImportResult result = importService.importCharacterCsv(csv("""
                name_ko,name_en,method
                본인,Self,gemini
                "  박두만   형사 ",Detective Park Du-man,gemini
                성기훈,Seong Gi-hun,rule
                빈칸,,gemini
                """));

        assertThat(result).isEqualTo(new NameTranslationImportResult(4, 2, 1, 0, 1, 0));
        assertThat(existing.getNameEn()).isEqualTo("Self");
        ArgumentCaptor<CharacterNameTranslation> saved = ArgumentCaptor.forClass(CharacterNameTranslation.class);
        verify(characterRepository, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(CharacterNameTranslation::getNameKo)
                .containsExactly("박두만 형사", "성기훈");
    }

    @Test
    void 배역_표기는_원문_공백이_달라도_찾고_한국어_요청은_조회하지_않는다() {
        CharacterNameLoader loader = new CharacterNameLoader(characterRepository);
        when(characterRepository.findByNameKoIn(anyCollection()))
                .thenReturn(List.of(new CharacterNameTranslation("박두만 형사", "Detective Park Du-man", "gemini")));

        Map<String, String> names = loader.names(Arrays.asList("박두만  형사", null, "없는 배역"), "ja");

        assertThat(names).isEqualTo(Map.of("박두만  형사", "Detective Park Du-man"));
        assertThat(loader.names(List.of("박두만 형사"), "ko")).isEmpty();
        verify(characterRepository, times(1)).findByNameKoIn(anyCollection());
    }

    @Test
    void 감독_이름은_인물_ID_가_없으면_원문이고_한국어_요청은_조회하지_않는다() {
        DirectorNameLoader loader = new DirectorNameLoader(directorRepository);
        when(directorRepository.findByTmdbPersonIdInAndLanguage(anyCollection(), eq("zh")))
                .thenReturn(List.of(new DirectorTranslation(1234L, "zh", "黄东赫", "tmdb:zh-CN")));

        Map<Long, String> names = loader.names(Arrays.asList(1234L, null), "zh");

        assertThat(DirectorNameLoader.nameOf(names, 1234L, "황동혁")).isEqualTo("黄东赫");
        assertThat(DirectorNameLoader.nameOf(names, null, "황동혁")).isEqualTo("황동혁");
        assertThat(loader.names(List.of(1234L), "ko")).isEmpty();
        verify(directorRepository, never()).findByTmdbPersonIdInAndLanguage(anyCollection(), eq("ko"));
    }

    @Test
    void 출연_순서_채우기_단계에서_비어_있는_감독_ID_만_채운다() throws IOException {
        Content content = mock(Content.class);
        when(content.getTmdbId()).thenReturn(93405L);
        Video video = Video.builder().content(content).title("오징어 게임").director("황동혁").build();
        VideoRepository videoRepository = mock(VideoRepository.class);
        when(videoRepository.findAll()).thenReturn(List.of(video));
        ActorRepository actorRepository = mock(ActorRepository.class);
        VideoCastOrderFillService service = new VideoCastOrderFillService(videoRepository, actorRepository,
                mock(VideoActorRepository.class));
        Path csv = csv("ID,제목,감독_이름,감독_ID\n93405,오징어 게임,황동혁,1234\n");

        CastOrderFillResult first = service.fillCastOrder(csv);
        CastOrderFillResult second = service.fillCastOrder(csv);

        assertThat(video.getDirectorTmdbId()).isEqualTo(1234L);
        assertThat(first.directorsFilled()).isEqualTo(1);
        assertThat(second.directorsFilled()).isZero();
    }

    private Path csv(String content) throws IOException {
        Path path = tempDir.resolve("crew_" + System.nanoTime() + ".csv");
        Files.writeString(path, content, StandardCharsets.UTF_8);
        return path;
    }
}
