package com.init.kwave.video;

import com.init.kwave.video.service.CharacterNameLoader;
import com.init.kwave.video.service.DirectorNameLoader;
import com.init.kwave.video.service.ActorNameLoader;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.VideoService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VideoServiceOstPageTest {

    @Mock
    private VideoRepository videoRepository;

    @Mock

    private ActorNameLoader actorNameLoader;


    @Mock


    private DirectorNameLoader directorNameLoader;



    @Mock


    private CharacterNameLoader characterNameLoader;



    @InjectMocks
    private VideoService videoService;

    @Test
    void 없는_영상의_OST_를_요청하면_404_예외() {
        when(videoRepository.existsById(99999999)).thenReturn(false);

        assertThatThrownBy(() -> videoService.getVideoOsts(99999999, PageRequest.of(0, 20), "en"))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void 없는_영상의_연관_작품을_요청하면_404_예외() {
        when(videoRepository.existsById(99999999)).thenReturn(false);

        assertThatThrownBy(() -> videoService.getRelatedVideos(99999999, "en", PageRequest.of(0, 20)))
                .isInstanceOf(EntityNotFoundException.class);
    }
}
