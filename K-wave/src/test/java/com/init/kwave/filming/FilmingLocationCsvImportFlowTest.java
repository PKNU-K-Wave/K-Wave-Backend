package com.init.kwave.filming;

import com.init.kwave.content.entity.Category;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.filming.dto.FilmingLocationImportResult;
import com.init.kwave.filming.dto.FilmingLocationTranslationImportResult;
import com.init.kwave.filming.entity.FilmingLocation;
import com.init.kwave.filming.entity.FilmingLocationTranslation;
import com.init.kwave.filming.repository.FilmingLocationRepository;
import com.init.kwave.filming.repository.FilmingLocationTranslationRepository;
import com.init.kwave.filming.service.FilmingLocationCsvImportService;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.VideoRepository;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// #173: 촬영지·번역 CSV 적재 — DB 를 CSV 와 같게 맞추는지 H2 에서 실제 쿼리로 확인한다
@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:filminglocation;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class FilmingLocationCsvImportFlowTest {

    private static final String HEADER =
            "tmdb_id,video_title,place_name,place_name_en,region,scene,latitude,longitude,image_url,map_url\n";
    private static final String TRANSLATION_HEADER = "tmdb_id,place_name,language,name,region,scene,source\n";
    private static final String MAP = "https://www.google.com/maps/search/?api=1&query=";

    @Autowired TestEntityManager em;
    @Autowired ContentRepository contentRepository;
    @Autowired VideoRepository videoRepository;
    @Autowired FilmingLocationRepository locationRepository;
    @Autowired FilmingLocationTranslationRepository translationRepository;
    @TempDir Path dir;

    private FilmingLocationCsvImportService importer;
    private Integer goblin;
    private Integer twentyFive;

    @BeforeEach
    void setUp() {
        Category category = em.persist(Category.builder().code("VIDEO").build());
        Subcategory drama = em.persist(Subcategory.builder().category(category).code("DRAMA").build());
        goblin = video(drama, 67915L, "도깨비");
        twentyFive = video(drama, 129888L, "스물다섯 스물하나");
        flushAndClear();
        importer = new FilmingLocationCsvImportService(contentRepository, videoRepository, locationRepository,
                translationRepository);
    }

    @Test
    void 처음_적재하면_맞는_줄만_작품_안_순서대로_넣고_나머지는_이유별로_센다() throws IOException {
        FilmingLocationImportResult result = importer.importLocationCsv(csv(HEADER
                + "67915,도깨비,덕수궁 돌담길,Deoksugung,서울,마주치는 장면,37.566,126.974,https://tong.visitkorea.or.kr/a.jpg," + MAP + "37.566%2C126.974\n"
                + "67915,도깨비,한미서점,,인천,책방 앞을 걷는 장면,,,," + MAP + "%ED%95%9C%EB%AF%B8\n"
                + "129888,스물다섯 스물하나,한벽터널,,전북,,35.81,,http://tong.visitkorea.or.kr/b.jpg," + MAP + "x\n"
                + "999999,없는 작품,어딘가,,서울,,,,," + MAP + "y\n"
                + "67915,도깨비,지도 없음,,서울,,,,,\n"
                + "67915,도깨비,http 지도,,서울,,,,,http://maps.google.com/x\n"
                + "67915,도깨비,한미서점,,인천,두 번째 줄,,,," + MAP + "z\n"));
        flushAndClear();

        assertThat(result).isEqualTo(new FilmingLocationImportResult(7, 3, 0, 0, 1, 3));
        List<FilmingLocation> goblinPlaces = locationRepository.findByContentIdOrderBySortOrderAsc(goblin);
        assertThat(goblinPlaces).extracting(FilmingLocation::getPlaceName).containsExactly("덕수궁 돌담길", "한미서점");
        assertThat(goblinPlaces.get(0).getLatitude()).isEqualTo(37.566);
        assertThat(goblinPlaces.get(1).getScene()).isEqualTo("책방 앞을 걷는 장면");
        FilmingLocation tunnel = locationRepository.findByContentIdOrderBySortOrderAsc(twentyFive).get(0);
        assertThat(tunnel.getLatitude()).as("경도가 없으면 좌표를 둘 다 비움").isNull();
        assertThat(tunnel.getImageUrl()).as("http 사진은 https 화면에서 막혀 넣지 않음").isNull();
        assertThat(tunnel.getScene()).isNull();
    }

    @Test
    void 다시_적재하면_바뀐_곳은_고치고_CSV_에_없는_곳은_번역까지_지운다() throws IOException {
        importer.importLocationCsv(csv(HEADER
                + "67915,도깨비,덕수궁 돌담길,,서울,마주치는 장면,,,," + MAP + "a\n"
                + "67915,도깨비,한미서점,,인천,책방,,,," + MAP + "b\n"));
        flushAndClear();
        importer.importTranslationCsv(csv(TRANSLATION_HEADER
                + "67915,한미서점,en,Hanmi Bookstore,Incheon,Bookstore,machine\n"));
        flushAndClear();

        FilmingLocationImportResult second = importer.importLocationCsv(csv(HEADER
                + "67915,도깨비,덕수궁 돌담길,,서울,도깨비와 저승사자가 마주치는 장면,,,," + MAP + "a\n"));
        flushAndClear();

        assertThat(second).isEqualTo(new FilmingLocationImportResult(1, 0, 1, 1, 0, 0));
        assertThat(locationRepository.findByContentIdOrderBySortOrderAsc(goblin))
                .extracting(FilmingLocation::getScene).containsExactly("도깨비와 저승사자가 마주치는 장면");
        assertThat(translationRepository.findAll()).isEmpty();
    }

    @Test
    void 같은_내용을_다시_적재하면_아무것도_바뀌지_않는다() throws IOException {
        String body = HEADER + "67915,도깨비,덕수궁 돌담길,,서울,장면,37.5,126.9,https://x/a.jpg," + MAP + "a\n";
        importer.importLocationCsv(csv(body));
        flushAndClear();

        assertThat(importer.importLocationCsv(csv(body))).isEqualTo(new FilmingLocationImportResult(1, 0, 0, 0, 0, 0));
    }

    @Test
    void 유효한_줄이_없으면_아무것도_지우지_않고_멈춘다() throws IOException {
        importer.importLocationCsv(csv(HEADER + "67915,도깨비,덕수궁 돌담길,,서울,,,,," + MAP + "a\n"));
        flushAndClear();

        assertThatThrownBy(() -> importer.importLocationCsv(csv(HEADER + "67915,도깨비,지도 없음,,서울,,,,,\n")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("아무것도 지우지 않음");
        assertThatThrownBy(() -> importer.importLocationCsv(csv(HEADER)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(locationRepository.findAll()).hasSize(1);
    }

    @Test
    void 번역은_촬영지에_붙여_넣고_다시_적재하면_고치며_못_붙이는_줄은_이유별로_센다() throws IOException {
        importer.importLocationCsv(csv(HEADER
                + "67915,도깨비,덕수궁 돌담길,,서울,마주치는 장면,,,," + MAP + "a\n"));
        flushAndClear();

        FilmingLocationTranslationImportResult first = importer.importTranslationCsv(csv(TRANSLATION_HEADER
                + "67915,덕수궁 돌담길,en,Deoksugung Stone Wall Road,Seoul,They run into each other,machine\n"
                + "67915,덕수궁 돌담길,ja,徳寿宮石垣道,ソウル,,machine\n"
                + "67915,덕수궁 돌담길,ko,덕수궁 돌담길,서울,장면,machine\n"
                + "67915,덕수궁 돌담길,zh,,首尔,场景,machine\n"
                + "67915,한미서점,en,Hanmi Bookstore,Incheon,x,machine\n"
                + "999999,덕수궁 돌담길,en,x,Seoul,x,machine\n"));
        flushAndClear();
        FilmingLocationTranslationImportResult second = importer.importTranslationCsv(csv(TRANSLATION_HEADER
                + "67915,덕수궁 돌담길,en,Deoksugung Stonewall Walkway,Seoul,They run into each other,machine\n"
                + "67915,덕수궁 돌담길,ja,徳寿宮石垣道,ソウル,,machine\n"));
        flushAndClear();

        assertThat(first).isEqualTo(new FilmingLocationTranslationImportResult(6, 2, 0, 1, 1, 2));
        assertThat(second).isEqualTo(new FilmingLocationTranslationImportResult(2, 0, 1, 0, 0, 0));
        Integer locationId = locationRepository.findByContentIdOrderBySortOrderAsc(goblin).get(0).getLocationId();
        FilmingLocationTranslation en = translationRepository
                .findById(new FilmingLocationTranslation.Key(locationId, "en")).orElseThrow();
        assertThat(en.getPlaceName()).isEqualTo("Deoksugung Stonewall Walkway");
        assertThat(translationRepository.findById(new FilmingLocationTranslation.Key(locationId, "ja")).orElseThrow()
                .getScene()).isNull();
    }

    private Integer video(Subcategory subcategory, Long tmdbId, String title) {
        Content content = em.persist(Content.builder().subcategory(subcategory).tmdbId(tmdbId).build());
        return em.persist(Video.builder().content(content).title(title).build()).getContentId();
    }

    private Path csv(String body) throws IOException {
        Path file = Files.createTempFile(dir, "filming", ".csv");
        Files.writeString(file, body, StandardCharsets.UTF_8);
        return file;
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }
}
