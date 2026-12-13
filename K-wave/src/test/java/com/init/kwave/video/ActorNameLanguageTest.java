package com.init.kwave.video;

import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.video.dto.ActorProfileResponse;
import com.init.kwave.video.dto.RelatedContentResponse;
import com.init.kwave.video.entity.Actor;
import com.init.kwave.video.entity.ActorTranslation;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.ActorTranslationRepository;
import com.init.kwave.video.repository.RelatedVideoRow;
import com.init.kwave.video.repository.SharedActorRow;
import com.init.kwave.video.repository.VideoActorRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.ActorNameLoader;
import com.init.kwave.video.service.ActorService;
import com.init.kwave.video.service.RelatedVideoService;
import com.init.kwave.video.service.VideoBatchLoader;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// #114: 배우 이름을 요청 언어로 보여 주고 원문은 originalName 으로 같이 보낸다
class ActorNameLanguageTest {

    private final ActorTranslationRepository translationRepository = mock(ActorTranslationRepository.class);
    private final ActorNameLoader loader = new ActorNameLoader(translationRepository);

    @Test
    void 번역이_있으면_요청_언어_이름이고_한국어_요청은_번역을_찾지_않는다() {
        when(translationRepository.findByActorIdInAndLanguage(anyCollection(), eq("en")))
                .thenReturn(List.of(new ActorTranslation(1, "en", "Seo Hyun-jin", "tmdb:en-US")));

        assertThat(loader.names(List.of(1, 2), "en")).isEqualTo(Map.of(1, "Seo Hyun-jin"));
        assertThat(loader.names(List.of(1, 2), "ko")).isEmpty();
        assertThat(loader.names(List.of(), "en")).isEmpty();
        verify(translationRepository, never()).findByActorIdInAndLanguage(anyCollection(), eq("ko"));
    }

    @Test
    void 배우_프로필은_요청_언어_이름과_원문_이름을_같이_보낸다() {
        ActorRepository actorRepository = mock(ActorRepository.class);
        VideoActorRepository videoActorRepository = mock(VideoActorRepository.class);
        ActorService actorService = new ActorService(actorRepository, videoActorRepository, mock(VideoRepository.class),
                mock(VideoBatchLoader.class), loader, mock(com.init.kwave.video.service.CharacterNameLoader.class),
                mock(com.init.kwave.video.service.ActorNameIndex.class));
        Actor actor = Actor.builder().tmdbPersonId(1234L).name("서현진").build();
        ReflectionTestUtils.setField(actor, "actorId", 1);
        when(actorRepository.findById(1)).thenReturn(Optional.of(actor));
        when(translationRepository.findByActorIdInAndLanguage(anyCollection(), eq("zh")))
                .thenReturn(List.of(new ActorTranslation(1, "zh", "徐玄振", "tmdb:zh-CN")));

        ActorProfileResponse zh = actorService.getActorProfile(1, "zh");
        ActorProfileResponse ja = actorService.getActorProfile(1, "ja");

        assertThat(zh.name()).isEqualTo("徐玄振");
        assertThat(zh.originalName()).isEqualTo("서현진");
        // 일본어 번역 행이 없으면 원문 이름
        assertThat(ja.name()).isEqualTo("서현진");
    }

    @Test
    void 관련작_공통_출연_배우도_요청_언어_이름이다() {
        VideoActorRepository videoActorRepository = mock(VideoActorRepository.class);
        VideoRepository videoRepository = mock(VideoRepository.class);
        RelatedVideoService service = new RelatedVideoService(videoActorRepository, videoRepository,
                mock(VideoBatchLoader.class), loader);
        RelatedVideoRow related = mock(RelatedVideoRow.class);
        when(related.getContentId()).thenReturn(30);
        when(videoActorRepository.findRelatedVideos(eq(10), anyInt(), any())).thenReturn(new PageImpl<>(List.of(related)));
        Video video = video(30);
        when(videoRepository.findByContentIdIn(List.of(30))).thenReturn(List.of(video));
        SharedActorRow shared = mock(SharedActorRow.class);
        when(shared.getContentId()).thenReturn(30);
        when(shared.getActorId()).thenReturn(196);
        when(shared.getName()).thenReturn("이정재");
        when(videoActorRepository.findSharedActors(10, List.of(30))).thenReturn(List.of(shared));
        when(translationRepository.findByActorIdInAndLanguage(anyCollection(), eq("en")))
                .thenReturn(List.of(new ActorTranslation(196, "en", "Lee Jung-jae", "tmdb:en-US")));

        RelatedContentResponse item = service.getRelated(10, "en", PageRequest.of(0, 5)).getContent().get(0);

        assertThat(item.sharedActors()).extracting(a -> a.name() + "/" + a.originalName())
                .containsExactly("Lee Jung-jae/이정재");
    }

    private static Video video(int contentId) {
        Video video = mock(Video.class);
        Content content = mock(Content.class);
        Subcategory subcategory = mock(Subcategory.class);
        when(video.getContentId()).thenReturn(contentId);
        when(video.getContent()).thenReturn(content);
        when(content.getSubcategory()).thenReturn(subcategory);
        when(subcategory.getCode()).thenReturn("DRAMA");
        when(video.getTitle()).thenReturn("오징어 게임");
        return video;
    }
}
