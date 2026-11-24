package com.init.kwave.video;

import com.init.kwave.video.dto.ActorTranslationImportResult;
import com.init.kwave.video.entity.Actor;
import com.init.kwave.video.entity.ActorTranslation;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.ActorTranslationRepository;
import com.init.kwave.video.service.ActorTranslationCsvImportService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ActorTranslationCsvImportServiceTest {

    @Mock
    private ActorRepository actorRepository;
    @Mock
    private ActorTranslationRepository translationRepository;

    @InjectMocks
    private ActorTranslationCsvImportService service;

    @TempDir
    Path tempDir;

    @Test
    void TMDB_인물_ID_로_배우를_찾아_언어별_이름을_넣고_있으면_바꾼다() throws IOException {
        when(actorRepository.findAll()).thenReturn(List.of(actor(1, 1234L, "서현진"), actor(2, 5678L, "손상연")));
        ActorTranslation existing = new ActorTranslation(1, "en", "Seo Hyunjin", "old");
        when(translationRepository.findAll()).thenReturn(List.of(existing));
        when(translationRepository.save(any(ActorTranslation.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Path csv = csv("""
                tmdb_person_id,name_ko,language,name,source
                1234,서현진,en,Seo Hyun-jin,tmdb:en-US
                1234,서현진,zh,徐玄振,tmdb:zh-CN
                5678,손상연,zh,孙相渊,tmdb:zh-TW→간체 변환
                5678,손상연,ko,손상연,tmdb
                9999,없는배우,en,Nobody,tmdb:en-US
                5678,손상연,ja, ,tmdb:ja-JP
                """);

        ActorTranslationImportResult result = service.importTranslationCsv(csv);

        assertThat(result).isEqualTo(new ActorTranslationImportResult(6, 2, 1, 1, 1, 1));
        assertThat(existing.getName()).isEqualTo("Seo Hyun-jin");
        assertThat(existing.getSource()).isEqualTo("tmdb:en-US");
        ArgumentCaptor<ActorTranslation> saved = ArgumentCaptor.forClass(ActorTranslation.class);
        verify(translationRepository, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(ActorTranslation::getActorId, ActorTranslation::getLanguage,
                        ActorTranslation::getName, ActorTranslation::getSource)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1, "zh", "徐玄振", "tmdb:zh-CN"),
                        org.assertj.core.groups.Tuple.tuple(2, "zh", "孙相渊", "tmdb:zh-TW→간체 변환"));
    }

    @Test
    void BOM_이_있는_CSV_도_읽고_파일이_없으면_예외() throws IOException {
        when(actorRepository.findAll()).thenReturn(List.of(actor(1, 1234L, "서현진")));
        when(translationRepository.findAll()).thenReturn(List.of());
        Path csv = csv("﻿tmdb_person_id,name_ko,language,name,source\n1234,서현진,ja,ソ・ヒョンジン,tmdb:ja-JP\n");

        assertThat(service.importTranslationCsv(csv).inserted()).isEqualTo(1);
        assertThatThrownBy(() -> service.importTranslationCsv(tempDir.resolve("missing.csv")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private Path csv(String content) throws IOException {
        Path path = tempDir.resolve("actor_name_" + System.nanoTime() + ".csv");
        Files.writeString(path, content, StandardCharsets.UTF_8);
        return path;
    }

    private static Actor actor(int actorId, long tmdbPersonId, String name) {
        Actor actor = Actor.builder().tmdbPersonId(tmdbPersonId).name(name).build();
        ReflectionTestUtils.setField(actor, "actorId", actorId);
        return actor;
    }
}
