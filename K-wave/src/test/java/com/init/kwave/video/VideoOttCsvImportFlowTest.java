package com.init.kwave.video;

import com.init.kwave.content.entity.Category;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.video.dto.VideoOttImportResult;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.entity.VideoOttLink;
import com.init.kwave.video.repository.VideoOttLinkRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.VideoOttCsvImportService;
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
import static org.assertj.core.groups.Tuple.tuple;

// #151: OTT 바로가기 CSV 적재 — DB 를 CSV 와 같게 맞추는지 H2 에서 실제 쿼리로 확인한다
@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:videoott;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class VideoOttCsvImportFlowTest {

    private static final String HEADER = "tmdb_id,video_title,provider,url,wikidata_id\n";

    @Autowired TestEntityManager em;
    @Autowired ContentRepository contentRepository;
    @Autowired VideoRepository videoRepository;
    @Autowired VideoOttLinkRepository ottLinkRepository;
    @TempDir Path dir;

    private VideoOttCsvImportService importer;
    private Integer parasite;
    private Integer squidGame;

    @BeforeEach
    void setUp() {
        Category category = em.persist(Category.builder().code("VIDEO").build());
        Subcategory movie = em.persist(Subcategory.builder().category(category).code("MOVIE").build());
        parasite = video(movie, 496243L, "기생충");
        squidGame = video(movie, 93405L, "오징어 게임");
        flushAndClear();
        importer = new VideoOttCsvImportService(contentRepository, videoRepository, ottLinkRepository);
    }

    @Test
    void 처음_적재하면_허용된_OTT_주소만_넣고_나머지는_이유별로_센다() throws IOException {
        VideoOttImportResult result = importer.importOttCsv(csv(HEADER
                + "496243,기생충,netflix,https://www.netflix.com/title/81221938,Q1\n"
                + "496243,기생충,disney,https://www.disneyplus.com/movies/wd/yubu,Q1\n"
                + "93405,오징어 게임,netflix,https://www.netflix.com/title/81040344,Q2\n"
                + "999999,없는 작품,netflix,https://www.netflix.com/title/1,Q3\n"
                + "93405,오징어 게임,tving,https://www.tving.com/x,Q2\n"
                + "93405,오징어 게임,netflix,javascript:alert(1),Q2\n"
                + "93405,오징어 게임,disney,https://evil.example/www.disneyplus.com/,Q2\n"));
        flushAndClear();

        assertThat(result).isEqualTo(new VideoOttImportResult(7, 3, 0, 0, 1, 3));
        assertThat(ottLinkRepository.findByContentIdOrderByProvider(parasite))
                .extracting(VideoOttLink::getProvider, VideoOttLink::getUrl)
                .containsExactly(tuple("disney", "https://www.disneyplus.com/movies/wd/yubu"),
                        tuple("netflix", "https://www.netflix.com/title/81221938"));
    }

    @Test
    void BOM_이_붙은_CSV_도_읽는다() throws IOException {
        VideoOttImportResult result = importer.importOttCsv(csv("﻿" + HEADER
                + "496243,기생충,netflix,https://www.netflix.com/title/81221938,Q1\n"));

        assertThat(result.inserted()).isEqualTo(1);
    }

    private Integer video(Subcategory subcategory, Long tmdbId, String title) {
        Content content = em.persist(Content.builder().subcategory(subcategory).tmdbId(tmdbId).build());
        return em.persist(Video.builder().content(content).title(title).build()).getContentId();
    }

    private Path csv(String body) throws IOException {
        Path file = Files.createTempFile(dir, "ott", ".csv");
        Files.writeString(file, body, StandardCharsets.UTF_8);
        return file;
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }
}
