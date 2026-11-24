package com.init.kwave.video;

import com.init.kwave.video.service.ActorNameLoader;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.video.dto.RelatedContentResponse;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.RelatedVideoRow;
import com.init.kwave.video.repository.SharedActorRow;
import com.init.kwave.video.repository.VideoActorRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.RelatedVideoService;
import com.init.kwave.video.service.VideoBatchLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RelatedVideoServiceTest {

    @Mock
    private VideoActorRepository videoActorRepository;
    @Mock
    private VideoRepository videoRepository;
    @Mock
    private VideoBatchLoader videoBatchLoader;

    @Mock

    private ActorNameLoader actorNameLoader;


    @InjectMocks
    private RelatedVideoService service;

    @Test
    void 관련도_순서를_유지하고_함께_나온_배우를_붙인다() {
        Pageable pageable = PageRequest.of(0, 12);
        RelatedVideoRow first = row(30, 2L);
        RelatedVideoRow second = row(20, 1L);
        SharedActorRow lee = shared(30, 196, "이정재");
        SharedActorRow park = shared(30, 7, "박해수");
        SharedActorRow wi = shared(20, 8, "위하준");
        Video video30 = video(30, "헌트");
        Video video20 = video(20, "미드나이트");
        when(videoActorRepository.findRelatedVideos(eq(1351), anyInt(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(first, second), pageable, 69));
        when(videoRepository.findByContentIdIn(List.of(30, 20))).thenReturn(List.of(video20, video30));
        when(videoBatchLoader.translations(List.of(30, 20), "en")).thenReturn(Map.of());
        when(videoActorRepository.findSharedActors(1351, List.of(30, 20))).thenReturn(List.of(lee, park, wi));

        Page<RelatedContentResponse> page = service.getRelated(1351, "en", pageable);

        assertThat(page.getTotalElements()).isEqualTo(69);
        assertThat(page.getContent()).extracting(RelatedContentResponse::contentId).containsExactly(30, 20);
        assertThat(page.getContent().get(0).sharedActors()).extracting("name").containsExactly("이정재", "박해수");
        assertThat(page.getContent().get(0).posterThumbUrl()).contains("/w342/");
    }

    @Test
    void 연관_작품이_없으면_추가_조회_없이_빈_페이지() {
        Pageable pageable = PageRequest.of(0, 12);
        when(videoActorRepository.findRelatedVideos(eq(628), anyInt(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        Page<RelatedContentResponse> page = service.getRelated(628, "en", pageable);

        assertThat(page.getContent()).isEmpty();
        verify(videoRepository, never()).findByContentIdIn(org.mockito.ArgumentMatchers.anyList());
    }

    private RelatedVideoRow row(int contentId, long sharedCount) {
        RelatedVideoRow row = mock(RelatedVideoRow.class);
        when(row.getContentId()).thenReturn(contentId);
        org.mockito.Mockito.lenient().when(row.getSharedCount()).thenReturn(sharedCount);
        return row;
    }

    private SharedActorRow shared(int contentId, int actorId, String name) {
        SharedActorRow row = mock(SharedActorRow.class);
        when(row.getContentId()).thenReturn(contentId);
        when(row.getActorId()).thenReturn(actorId);
        when(row.getName()).thenReturn(name);
        return row;
    }

    private Video video(int contentId, String title) {
        Video video = mock(Video.class);
        Content content = mock(Content.class);
        Subcategory subcategory = mock(Subcategory.class);
        when(video.getContentId()).thenReturn(contentId);
        when(video.getContent()).thenReturn(content);
        when(content.getSubcategory()).thenReturn(subcategory);
        when(subcategory.getCode()).thenReturn("MOVIE");
        when(video.getTitle()).thenReturn(title);
        when(video.getPosterUrl()).thenReturn("https://image.tmdb.org/t/p/original/" + contentId + ".jpg");
        return video;
    }
}
