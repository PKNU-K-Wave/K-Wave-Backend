package com.init.kwave.video;

import com.init.kwave.content.entity.Category;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.video.dto.VideoTrailerImportResult;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.entity.VideoTrailer;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.repository.VideoTrailerRepository;
import com.init.kwave.video.service.VideoTrailerCsvImportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// #161: 예고편 CSV 적재 — DB 를 CSV 와 같게 맞추는지 H2 에서 실제 쿼리로 확인한다
@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:videotrailer;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class VideoTrailerCsvImportFlowTest {

    private static final String HEADER = "tmdb_id,video_type,video_title,youtube_key,kind,language,name\n";

    @Autowired TestEntityManager em;
    @Autowired ContentRepository contentRepository;
    @Autowired VideoRepository videoRepository;
    @Autowired VideoTrailerRepository trailerRepository;
    @TempDir Path dir;

    private VideoTrailerCsvImportService importer;
    private Integer brother;
    private Integer rookie;

    @BeforeEach
    void setUp() {
        Category category = em.persist(Category.builder().code("VIDEO").build());
        Subcategory movie = em.persist(Subcategory.builder().category(category).code("MOVIE").build());
        brother = video(movie, 412485L, "형");
        rookie = video(movie, 101399L, "편의점 샛별이");
        flushAndClear();
        importer = new VideoTrailerCsvImportService(contentRepository, videoRepository, trailerRepository);
    }

    @Test
    void 처음_적재하면_맞는_줄만_넣고_나머지는_이유별로_센다() throws IOException {
        VideoTrailerImportResult result = importer.importTrailerCsv(csv(HEADER
                + "412485,영화,형,ls6_sLGtcwM,Trailer,en,MY ANNOYING BROTHER Official Trailer\n"
                + "101399,TV,편의점 샛별이,WGKJ08gEnh4,Teaser,ko,\n"
                + "999999,영화,없는 작품,vdaRGnrkWF0,Trailer,en,x\n"
                + "412485,영화,형,short,Trailer,en,x\n"
                + "412485,영화,형,ls6_sLGtcwM,Clip,en,x\n"));
        flushAndClear();

        assertThat(result).isEqualTo(new VideoTrailerImportResult(5, 2, 0, 0, 1, 2));
        VideoTrailer trailer = trailerRepository.findById(brother).orElseThrow();
        assertThat(trailer.getYoutubeKey()).isEqualTo("ls6_sLGtcwM");
        assertThat(trailer.getName()).isEqualTo("MY ANNOYING BROTHER Official Trailer");
        assertThat(trailerRepository.findById(rookie).orElseThrow().getName()).isNull();
    }

    @Test
    void 다시_적재하면_영상은_고치고_CSV_에_없는_줄은_지운다() throws IOException {
        importer.importTrailerCsv(csv(HEADER
                + "412485,영화,형,ls6_sLGtcwM,Trailer,en,a\n"
                + "101399,TV,편의점 샛별이,WGKJ08gEnh4,Trailer,en,b\n"));
        flushAndClear();

        VideoTrailerImportResult second = importer.importTrailerCsv(csv(HEADER
                + "412485,영화,형,vdaRGnrkWF0,Teaser,ko,c\n"));
        flushAndClear();

        assertThat(second).isEqualTo(new VideoTrailerImportResult(1, 0, 1, 1, 0, 0));
        VideoTrailer trailer = trailerRepository.findById(brother).orElseThrow();
        assertThat(trailer.getYoutubeKey()).isEqualTo("vdaRGnrkWF0");
        assertThat(trailer.getKind()).isEqualTo("Teaser");
        assertThat(trailerRepository.findById(rookie)).isEmpty();
    }

    @Test
    void 같은_내용을_다시_적재하면_아무것도_바뀌지_않는다() throws IOException {
        String body = HEADER + "412485,영화,형,ls6_sLGtcwM,Trailer,en,a\n";
        importer.importTrailerCsv(csv(body));
        flushAndClear();

        assertThat(importer.importTrailerCsv(csv(body))).isEqualTo(new VideoTrailerImportResult(1, 0, 0, 0, 0, 0));
    }

    @Test
    void 유효한_줄이_없으면_아무것도_지우지_않고_멈춘다() throws IOException {
        importer.importTrailerCsv(csv(HEADER + "412485,영화,형,ls6_sLGtcwM,Trailer,en,a\n"));
        flushAndClear();

        assertThatThrownBy(() -> importer.importTrailerCsv(csv(HEADER + "412485,영화,형,short,Trailer,en,a\n")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("아무것도 지우지 않음");
        assertThatThrownBy(() -> importer.importTrailerCsv(csv(HEADER)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(trailerRepository.findAll()).hasSize(1);
    }

    private Integer video(Subcategory subcategory, Long tmdbId, String title) {
        Content content = em.persist(Content.builder().subcategory(subcategory).tmdbId(tmdbId).build());
        return em.persist(Video.builder().content(content).title(title).build()).getContentId();
    }

    private Path csv(String body) throws IOException {
        Path file = Files.createTempFile(dir, "trailer", ".csv");
        Files.writeString(file, body, StandardCharsets.UTF_8);
        return file;
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }
}
