package com.init.kwave.video;

import com.init.kwave.video.entity.Actor;
import com.init.kwave.video.entity.ActorTranslation;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.ActorTranslationRepository;
import com.init.kwave.video.service.ActorNameIndex;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// #143: 이름(한·영·중·일, 표기 변형)으로 배우 번호 찾기
class ActorNameIndexTest {

    private final ActorRepository actorRepository = mock(ActorRepository.class);
    private final ActorTranslationRepository translationRepository = mock(ActorTranslationRepository.class);
    private final ActorNameIndex index = new ActorNameIndex(actorRepository, translationRepository);

    @BeforeEach
    void 배우_데이터를_준비한다() {
        when(actorRepository.findAll()).thenReturn(List.of(
                actor(4, "최우식"), actor(340, "박서준"), actor(1, "송강호"),
                actor(10, "이지훈"), actor(11, "이지훈"), actor(21, "이지훈민"), actor(5, "IU")));
        when(translationRepository.findAll()).thenReturn(List.of(
                translation(4, "en", "Choi Woo-shik"), translation(4, "ja", "チェ・ウシク"), translation(4, "zh", "崔宇植"),
                translation(340, "en", "Park Seo-jun"), translation(340, "ja", "パク・ソジュン"),
                translation(1, "en", "Song Kang-ho"), translation(5, "en", "IU")));
    }

    @Test
    void 네_언어_이름과_표기_변형은_같은_배우를_찾는다() {
        for (String name : List.of("최우식", "Choi Woo-shik", "choi wooshik", "チェ・ウシク", "崔宇植", " 최 우식 ")) {
            assertThat(index.search(name)).as(name).containsExactly(4);
        }
        for (String name : List.of("박서준", "박 서준", "Park Seo-jun", "パク・ソジュン", "パクソジュン")) {
            assertThat(index.search(name)).as(name).containsExactly(340);
        }
    }

    @Test
    void 동명이인은_모두_찾는다() {
        assertThat(index.search("이지훈")).containsExactlyInAnyOrder(10, 11);
    }

    @Test
    void 정확_일치가_있으면_부분_일치는_붙이지_않는다() {
        // 이지훈민(21)은 이름에 이지훈이 들어 있지만 정확 일치가 있어서 빠진다
        assertThat(index.search("이지훈")).doesNotContain(21);
    }

    @Test
    void 정확_일치가_없으면_두_글자_이상일_때_부분_일치를_찾는다() {
        assertThat(index.search("우식")).containsExactly(4);
        assertThat(index.search("이지")).containsExactlyInAnyOrder(10, 11, 21);
    }

    @Test
    void 한_글자는_부분_일치를_찾지_않는다() {
        assertThat(index.search("이")).isEmpty();
    }

    @Test
    void 없는_이름과_빈_입력은_빈_결과다() {
        assertThat(index.search("없는배우")).isEmpty();
        assertThat(index.search("")).isEmpty();
        assertThat(index.search("  ")).isEmpty();
        assertThat(index.search(null)).isEmpty();
    }

    @Test
    void 원문과_번역이_같은_이름이어도_한_번만_나온다() {
        assertThat(index.search("iu")).containsExactly(5);
    }

    @Test
    void 한_번_불러오면_다시_읽지_않는다() {
        index.search("최우식");
        index.search("송강호");

        verify(actorRepository, times(1)).findAll();
        verify(translationRepository, times(1)).findAll();
    }

    @Test
    void 만료되면_다음_조회에서_다시_불러온다() {
        index.search("최우식");
        ReflectionTestUtils.setField(index, "snapshot", null);
        index.search("최우식");

        verify(actorRepository, times(2)).findAll();
    }

    @Test
    void 부분_일치가_많아도_상한까지만_돌려준다() {
        List<Actor> many = new ArrayList<>();
        for (int i = 100; i < 400; i++) {
            many.add(actor(i, "홍길동" + i));
        }
        when(actorRepository.findAll()).thenReturn(many);
        when(translationRepository.findAll()).thenReturn(List.of());

        assertThat(index.search("홍길동")).hasSize(200);
    }

    private static Actor actor(int actorId, String name) {
        Actor actor = Actor.builder().name(name).build();
        ReflectionTestUtils.setField(actor, "actorId", actorId);
        return actor;
    }

    private static ActorTranslation translation(int actorId, String language, String name) {
        return new ActorTranslation(actorId, language, name, "tmdb");
    }
}
