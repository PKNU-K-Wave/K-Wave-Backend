package com.init.kwave.video;

import com.init.kwave.video.dto.ActorSearchResponse;
import com.init.kwave.video.entity.Actor;
import com.init.kwave.video.repository.ActorFilmographyCountRow;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.VideoActorRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.ActorNameIndex;
import com.init.kwave.video.service.ActorNameLoader;
import com.init.kwave.video.service.ActorService;
import com.init.kwave.video.service.CharacterNameLoader;
import com.init.kwave.video.service.VideoBatchLoader;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// #143: 이름으로 배우 찾기 — 출연작 많은 순, 요청 언어 이름, 빈 결과
class ActorServiceSearchTest {

    private final ActorRepository actorRepository = mock(ActorRepository.class);
    private final VideoActorRepository videoActorRepository = mock(VideoActorRepository.class);
    private final ActorNameLoader actorNameLoader = mock(ActorNameLoader.class);
    private final ActorNameIndex actorNameIndex = mock(ActorNameIndex.class);
    private final ActorService actorService = new ActorService(actorRepository, videoActorRepository,
            mock(VideoRepository.class), mock(VideoBatchLoader.class), actorNameLoader,
            mock(CharacterNameLoader.class), actorNameIndex);

    @Test
    void 출연작_많은_순이고_같으면_actorId_순이다() {
        givenMatched(Set.of(10, 11, 12), Map.of(10, 3L, 11, 7L, 12, 7L));

        List<ActorSearchResponse> result = actorService.searchByName("이지훈", "ko", 10);

        assertThat(result).extracting(ActorSearchResponse::actorId).containsExactly(11, 12, 10);
        assertThat(result).extracting(ActorSearchResponse::filmographyCount).containsExactly(7L, 7L, 3L);
    }

    @Test
    void 출연_행이_없는_배우는_출연작_0_으로_뒤에_온다() {
        givenMatched(Set.of(10, 11), Map.of(11, 2L));

        List<ActorSearchResponse> result = actorService.searchByName("이지훈", "ko", 10);

        assertThat(result).extracting(ActorSearchResponse::actorId).containsExactly(11, 10);
        assertThat(result.get(1).filmographyCount()).isZero();
    }

    @Test
    void limit_만큼만_돌려준다() {
        givenMatched(Set.of(10, 11, 12), Map.of(10, 3L, 11, 7L, 12, 5L));

        assertThat(actorService.searchByName("이지훈", "ko", 2))
                .extracting(ActorSearchResponse::actorId).containsExactly(11, 12);
    }

    @Test
    void 이름은_요청_언어이고_번역이_없으면_한국어다() {
        givenMatched(Set.of(10, 11), Map.of(10, 3L, 11, 2L));
        when(actorNameLoader.names(anyCollection(), eq("ja"))).thenReturn(Map.of(10, "イ・ジフン"));

        List<ActorSearchResponse> result = actorService.searchByName("이지훈", "ja", 10);

        assertThat(result).extracting(ActorSearchResponse::name).containsExactly("イ・ジフン", "이지훈11");
        assertThat(result).extracting(ActorSearchResponse::nameKo).containsExactly("이지훈10", "이지훈11");
    }

    @Test
    void 찾은_배우가_없으면_빈_목록이고_DB를_더_읽지_않는다() {
        when(actorNameIndex.search("없는배우")).thenReturn(Set.of());

        assertThat(actorService.searchByName("없는배우", "en", 10)).isEmpty();
        verify(actorRepository, never()).findAllById(any());
        verify(videoActorRepository, never()).countByActorIds(any());
    }

    @Test
    void limit_이_1_미만이면_빈_목록이다() {
        givenMatched(Set.of(10), Map.of(10, 1L));

        assertThat(actorService.searchByName("이지훈", "ko", 0)).isEmpty();
    }

    @Test
    void 색인에는_있지만_DB에서_사라진_배우는_건너뛴다() {
        when(actorNameIndex.search("이지훈")).thenReturn(new LinkedHashSet<>(List.of(10, 99)));
        when(actorRepository.findAllById(any())).thenReturn(List.of(actor(10)));
        when(videoActorRepository.countByActorIds(anyCollection())).thenReturn(List.of());

        assertThat(actorService.searchByName("이지훈", "ko", 10))
                .extracting(ActorSearchResponse::actorId).containsExactly(10);
    }

    private void givenMatched(Set<Integer> ids, Map<Integer, Long> counts) {
        List<Actor> actors = ids.stream().map(ActorServiceSearchTest::actor).toList();
        List<ActorFilmographyCountRow> rows = counts.entrySet().stream()
                .map(entry -> row(entry.getKey(), entry.getValue())).toList();
        when(actorNameIndex.search(any())).thenReturn(ids);
        when(actorRepository.findAllById(any())).thenReturn(actors);
        when(videoActorRepository.countByActorIds(anyCollection())).thenReturn(rows);
    }

    private static Actor actor(int actorId) {
        Actor actor = Actor.builder().name("이지훈" + actorId).build();
        ReflectionTestUtils.setField(actor, "actorId", actorId);
        return actor;
    }

    private static ActorFilmographyCountRow row(int actorId, long count) {
        ActorFilmographyCountRow row = mock(ActorFilmographyCountRow.class);
        when(row.getActorId()).thenReturn(actorId);
        when(row.getFilmographyCount()).thenReturn(count);
        return row;
    }
}
