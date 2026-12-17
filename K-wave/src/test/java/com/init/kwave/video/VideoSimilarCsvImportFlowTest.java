package com.init.kwave.video;

import com.init.kwave.content.entity.Category;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.video.dto.VideoSimilarImportResult;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.entity.VideoSimilar;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.repository.VideoSimilarRepository;
import com.init.kwave.video.service.VideoSimilarCsvImportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// #167: 비슷한 작품 CSV 적재 — 기존 줄을 지우고 CSV 로 다시 채우는지, 일괄 삽입을 H2 에서 실제 쿼리로 확인한다
@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:videosimilar;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class VideoSimilarCsvImportFlowTest {

    private static final String HEADER = "tmdb_id,video_type,video_title,similar_tmdb_id,similar_video_type,similar_video_title,rank,score\n";

    @Autowired TestEntityManager em;
    @Autowired ContentRepository contentRepository;
    @Autowired VideoRepository videoRepository;
    @Autowired VideoSimilarRepository similarRepository;
    @Autowired DataSource dataSource;
    @TempDir Path dir;

    private VideoSimilarCsvImportService importer;
    private Integer cloy;
    private Integer goblin;
    private Integer twenty;

    @BeforeEach
    void setUp() {
        Category category = em.persist(Category.builder().code("VIDEO").build());
        Subcategory drama = em.persist(Subcategory.builder().category(category).code("DRAMA").build());
        cloy = video(drama, 94796L, "사랑의 불시착");
        goblin = video(drama, 67915L, "도깨비");
        twenty = video(drama, 64010L, "두번째 스무살");
        flushAndClear();
        importer = new VideoSimilarCsvImportService(contentRepository, videoRepository, similarRepository, new JdbcTemplate(dataSource));
    }

    @Test
    void 맞는_줄만_넣고_비슷한_순으로_읽는다() throws IOException {
        VideoSimilarImportResult result = importer.importSimilarCsv(csv(HEADER
                + "94796,drama,사랑의 불시착,64010,drama,두번째 스무살,2,0.71\n"
                + "94796,drama,사랑의 불시착,67915,drama,도깨비,1,0.83\n"
                + "67915,drama,도깨비,94796,drama,사랑의 불시착,1,0.83\n"
                // 없는 작품, 자기 자신, 순위·점수 형식 오류
                + "94796,drama,사랑의 불시착,999999,drama,없는 작품,3,0.5\n"
                + "94796,drama,사랑의 불시착,94796,drama,사랑의 불시착,1,1.0\n"
                + "94796,drama,사랑의 불시착,64010,drama,두번째 스무살,0,0.5\n"
                + "94796,drama,사랑의 불시착,64010,drama,두번째 스무살,1,1.5\n"));
        flushAndClear();

        assertThat(result).isEqualTo(new VideoSimilarImportResult(7, 3, 0, 1, 3));
        List<VideoSimilar> ofCloy = similarRepository.findByContentIdOrderByScoreDescSimilarContentIdAsc(cloy);
        assertThat(ofCloy).extracting(VideoSimilar::getSimilarContentId).containsExactly(goblin, twenty);
        assertThat(ofCloy.get(0).getRankNo()).isEqualTo(1);
        assertThat(ofCloy.get(0).getScore()).isEqualTo(0.83);
    }

    @Test
    void 다시_적재하면_기존_줄을_모두_지우고_CSV_로_채운다() throws IOException {
        importer.importSimilarCsv(csv(HEADER
                + "94796,drama,사랑의 불시착,67915,drama,도깨비,1,0.83\n"
                + "67915,drama,도깨비,94796,drama,사랑의 불시착,1,0.83\n"));
        flushAndClear();

        VideoSimilarImportResult second = importer.importSimilarCsv(csv(HEADER
                + "94796,drama,사랑의 불시착,64010,drama,두번째 스무살,1,0.9\n"));
        flushAndClear();

        assertThat(second).isEqualTo(new VideoSimilarImportResult(1, 1, 2, 0, 0));
        assertThat(similarRepository.findAll()).singleElement()
                .satisfies(s -> assertThat(s.getSimilarContentId()).isEqualTo(twenty));
    }

    @Test
    void 유효한_줄이_없으면_아무것도_지우지_않고_멈춘다() throws IOException {
        importer.importSimilarCsv(csv(HEADER + "94796,drama,사랑의 불시착,67915,drama,도깨비,1,0.83\n"));
        flushAndClear();

        assertThatThrownBy(() -> importer.importSimilarCsv(csv(HEADER + "94796,drama,사랑의 불시착,999999,drama,x,1,0.5\n")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("아무것도 지우지 않음");
        assertThatThrownBy(() -> importer.importSimilarCsv(csv(HEADER))).isInstanceOf(IllegalArgumentException.class);
        assertThat(similarRepository.findAll()).hasSize(1);
    }

    @Test
    void 한_번에_넣는_1000줄보다_많아도_나눠서_모두_넣는다() throws IOException {
        // 작품 40편의 모든 쌍 = 40 × 39 = 1,560줄
        Subcategory drama = em.find(Video.class, cloy).getContent().getSubcategory();
        List<Long> tmdbIds = java.util.stream.LongStream.rangeClosed(1, 40).map(i -> 5000 + i).boxed().toList();
        tmdbIds.forEach(id -> video(drama, id, "작품 " + id));
        flushAndClear();
        StringBuilder body = new StringBuilder(HEADER);
        for (Long from : tmdbIds) {
            int rank = 1;
            for (Long to : tmdbIds) {
                if (!from.equals(to)) {
                    body.append(from).append(",drama,a,").append(to).append(",drama,b,").append(rank++).append(",0.5\n");
                }
            }
        }

        VideoSimilarImportResult result = importer.importSimilarCsv(csv(body.toString()));
        flushAndClear();

        assertThat(result.inserted()).isEqualTo(1560);
        assertThat(similarRepository.count()).isEqualTo(1560);
    }

    private Integer video(Subcategory subcategory, Long tmdbId, String title) {
        Content content = em.persist(Content.builder().subcategory(subcategory).tmdbId(tmdbId).build());
        return em.persist(Video.builder().content(content).title(title).build()).getContentId();
    }

    private Path csv(String body) throws IOException {
        Path file = Files.createTempFile(dir, "similar", ".csv");
        Files.writeString(file, body, StandardCharsets.UTF_8);
        return file;
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }
}
