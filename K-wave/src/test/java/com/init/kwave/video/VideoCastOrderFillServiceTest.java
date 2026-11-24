package com.init.kwave.video;

import com.init.kwave.content.entity.Content;
import com.init.kwave.video.dto.CastOrderFillResult;
import com.init.kwave.video.entity.Actor;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.VideoActorRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.VideoCastOrderFillService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VideoCastOrderFillServiceTest {

    private static final String HEADER = "ID,제목,배우1_이름,배우1_ID,배우2_이름,배우2_ID,배우3_이름,배우3_ID,배우4_이름,배우4_ID,배우5_이름,배우5_ID\n";

    @Mock
    private VideoRepository videoRepository;
    @Mock
    private ActorRepository actorRepository;
    @Mock
    private VideoActorRepository videoActorRepository;

    @InjectMocks
    private VideoCastOrderFillService service;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        Video video = mock(Video.class);
        Content content = mock(Content.class);
        lenient().when(video.getContent()).thenReturn(content);
        lenient().when(content.getTmdbId()).thenReturn(93405L);
        lenient().when(video.getContentId()).thenReturn(1351);
        when(videoRepository.findAll()).thenReturn(List.of(video));
        Actor lee = actor(10, 1L);
        Actor lim = actor(20, 2L);
        when(actorRepository.findAll()).thenReturn(List.of(lee, lim));
    }

    @Test
    void CSV_배우_순서대로_출연_순서를_채운다() throws IOException {
        when(videoActorRepository.fillCastOrder(10, 1351, 1)).thenReturn(1);
        when(videoActorRepository.fillCastOrder(20, 1351, 2)).thenReturn(1);

        CastOrderFillResult result = service.fillCastOrder(csv("93405,오징어 게임,이정재,1,임시완,2,,,,,,\n"));

        verify(videoActorRepository).fillCastOrder(10, 1351, 1);
        verify(videoActorRepository).fillCastOrder(20, 1351, 2);
        assertThat(result).isEqualTo(new CastOrderFillResult(1, 2, 0, 0, 0, 0));
    }

    @Test
    void 이미_순서가_있으면_바꾸지_않은_것으로_센다() throws IOException {
        when(videoActorRepository.fillCastOrder(10, 1351, 1)).thenReturn(0);

        CastOrderFillResult result = service.fillCastOrder(csv("93405,오징어 게임,이정재,1,,,,,,,,\n"));

        assertThat(result).isEqualTo(new CastOrderFillResult(1, 0, 1, 0, 0, 0));
    }

    @Test
    void 영상이나_배우를_찾지_못하면_건너뛴다() throws IOException {
        CastOrderFillResult result = service.fillCastOrder(csv(
                "11111,없는작품,누군가,1,,,,,,,,\n" + "93405,오징어 게임,모르는배우,999,,,,,,,,\n"));

        assertThat(result).isEqualTo(new CastOrderFillResult(2, 0, 0, 1, 1, 0));
    }

    private Actor actor(int actorId, long tmdbPersonId) {
        Actor actor = mock(Actor.class);
        lenient().when(actor.getActorId()).thenReturn(actorId);
        lenient().when(actor.getTmdbPersonId()).thenReturn(tmdbPersonId);
        return actor;
    }

    private Path csv(String rows) throws IOException {
        Path file = tempDir.resolve("base.csv");
        Files.writeString(file, HEADER + rows, StandardCharsets.UTF_8);
        return file;
    }
}
