package com.init.kwave.video;

import com.init.kwave.video.service.CharacterNameLoader;
import com.init.kwave.video.service.ActorNameLoader;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.video.dto.FilmographyItemResponse;
import com.init.kwave.video.entity.Actor;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.entity.VideoActor;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.VideoActorRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.ActorService;
import com.init.kwave.video.service.VideoBatchLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ActorServiceFilmographyTest {

    @Mock
    private ActorRepository actorRepository;
    @Mock
    private VideoActorRepository videoActorRepository;
    @Mock
    private VideoRepository videoRepository;
    @Mock
    private VideoBatchLoader videoBatchLoader;

    @Mock

    private ActorNameLoader actorNameLoader;


    @Mock


    private CharacterNameLoader characterNameLoader;



    @InjectMocks
    private ActorService actorService;

    @Test
    void 필모그래피_항목에_투표_수_장르_번역_언어가_들어간다() {
        Actor actor = mock(Actor.class);
        VideoActor link = VideoActor.builder().actorId(196).contentId(1351).characterName("성기훈").castOrder(1).build();
        Video video = video(1351);
        ContentTranslation translation = mock(ContentTranslation.class);
        when(translation.getTitle()).thenReturn("오징어 게임");
        when(translation.getLanguage()).thenReturn("ko");
        when(actorRepository.findById(196)).thenReturn(Optional.of(actor));
        when(videoActorRepository.findByActorId(196)).thenReturn(List.of(link));
        when(videoBatchLoader.translations(List.of(1351), "en")).thenReturn(Map.of(1351, translation));
        when(videoBatchLoader.genres(List.of(1351), "en")).thenReturn(Map.of(1351, List.of("Drama", "Mystery")));
        when(videoRepository.findByContentIdIn(List.of(1351))).thenReturn(List.of(video));

        FilmographyItemResponse item = actorService.getFilmography(196, "en").get(0);

        assertThat(item.voteCount()).isEqualTo(17333);
        assertThat(item.genres()).containsExactly("Drama", "Mystery");
        assertThat(item.resolvedLanguage()).isEqualTo("ko");
        assertThat(item.characterName()).isEqualTo("성기훈");
    }

    private Video video(int contentId) {
        Video video = mock(Video.class);
        Content content = mock(Content.class);
        Subcategory subcategory = mock(Subcategory.class);
        when(video.getContentId()).thenReturn(contentId);
        when(video.getContent()).thenReturn(content);
        when(content.getSubcategory()).thenReturn(subcategory);
        when(subcategory.getCode()).thenReturn("DRAMA");
        when(video.getReleaseDate()).thenReturn(LocalDate.of(2021, 9, 17));
        when(video.getVoteAverage()).thenReturn(new BigDecimal("7.855"));
        when(video.getVoteCount()).thenReturn(17333);
        return video;
    }
}
