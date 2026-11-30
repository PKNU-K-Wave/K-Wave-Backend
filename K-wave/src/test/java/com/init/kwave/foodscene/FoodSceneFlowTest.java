package com.init.kwave.foodscene;

import com.init.kwave.content.entity.Category;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.entity.FoodCategory;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.foodscene.dto.FoodSceneImportResult;
import com.init.kwave.foodscene.dto.FoodSceneTranslationImportResult;
import com.init.kwave.foodscene.dto.FoodVideoResponse;
import com.init.kwave.foodscene.dto.VideoFoodResponse;
import com.init.kwave.foodscene.repository.FoodSceneRepository;
import com.init.kwave.foodscene.repository.FoodSceneTranslationRepository;
import com.init.kwave.foodscene.service.FoodSceneCsvImportService;
import com.init.kwave.foodscene.service.FoodSceneService;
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
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// 작품 속 음식 장면 CSV → 번역 CSV 적재 → 영상·음식 상세용 조회를 H2 에서 실제 쿼리로 확인한다 (#127)
@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:foodscene;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class FoodSceneFlowTest {

    private static final String SCENE_CSV = "tmdb_id,video_title,food_id,food_name,scene,source_url\n"
            + "496243,기생충,F039,짜파구리,연교가 짜파구리를 끓여 달라고 하는 장면,https://example.com/a\n"
            + "60957,별에서 온 그대,F099,프라이드치킨,천송이의 '눈 오는 날엔 치맥' 장면,\n"
            + "496243,기생충,F099,프라이드치킨,치킨 장면,\n"
            + "999999,없는 작품,F039,짜파구리,장면,\n"
            + "496243,기생충,F777,없는 음식,장면,\n"
            + "496243,기생충,F039,짜파구리,,\n";

    @Autowired TestEntityManager em;
    @Autowired ContentRepository contentRepository;
    @Autowired ContentRelationRepository contentRelationRepository;
    @Autowired ContentTranslationRepository contentTranslationRepository;
    @Autowired VideoRepository videoRepository;
    @Autowired FoodRepository foodRepository;
    @Autowired FoodSceneRepository foodSceneRepository;
    @Autowired FoodSceneTranslationRepository translationRepository;
    @TempDir Path dir;

    private FoodSceneCsvImportService importer;
    private FoodSceneService service;
    private Integer parasite;
    private Integer goblinStar;
    private Integer jjapaguri;
    private Integer chicken;

    @BeforeEach
    void setUp() {
        Category videoCategory = em.persist(Category.builder().code("VIDEO").build());
        Subcategory movie = em.persist(Subcategory.builder().category(videoCategory).code("MOVIE").build());
        Subcategory drama = em.persist(Subcategory.builder().category(videoCategory).code("DRAMA").build());
        Category foodCategory = em.persist(Category.builder().code("FOOD").build());
        Subcategory food = em.persist(Subcategory.builder().category(foodCategory).code("FOOD").build());
        em.getEntityManager().createNativeQuery("INSERT INTO food_category (code, sort_order, name_ko, name_en, name_zh, name_ja) "
                + "VALUES ('NOODLE', 1, '면', 'Noodles', '面', '麺')").executeUpdate();
        FoodCategory noodle = em.find(FoodCategory.class, "NOODLE");

        parasite = video(movie, 496243L, "기생충", 20000, LocalDate.of(2019, 5, 30));
        goblinStar = video(drama, 60957L, "별에서 온 그대", 500, LocalDate.of(2013, 12, 18));
        jjapaguri = food(food, noodle, "F039", "짜파구리");
        chicken = food(food, noodle, "F099", "프라이드치킨");
        em.persist(ContentTranslation.builder().contentId(parasite).language("en").title("Parasite").build());
        em.persist(ContentTranslation.builder().contentId(jjapaguri).language("en").title("Jjapaguri").build());
        em.persist(ContentTranslation.builder().contentId(jjapaguri).language("ko").title("짜파구리").build());
        flushAndClear();

        importer = new FoodSceneCsvImportService(contentRepository, contentRelationRepository, videoRepository,
                foodRepository, foodSceneRepository, translationRepository);
        service = new FoodSceneService(foodSceneRepository, translationRepository, contentTranslationRepository,
                foodRepository, videoRepository);
    }

    @Test
    void 장면_CSV는_영상과_음식을_FOOD_IN으로_잇고_다시_적재하면_장면만_덮어쓴다() throws IOException {
        FoodSceneImportResult first = importer.importSceneCsv(csv("scene.csv", SCENE_CSV));
        FoodSceneImportResult second = importer.importSceneCsv(csv("scene2.csv",
                "tmdb_id,video_title,food_id,food_name,scene,source_url\n"
                        + "496243,기생충,F039,짜파구리,한우를 넣은 짜파구리 장면,https://example.com/b\n"));
        flushAndClear();

        assertThat(first).isEqualTo(new FoodSceneImportResult(6, 3, 3, 0, 1, 1, 1));
        assertThat(second).isEqualTo(new FoodSceneImportResult(1, 0, 0, 1, 0, 0, 0));
        assertThat(contentRelationRepository.findByRelationType("FOOD_IN")).hasSize(3);
        assertThat(service.foodsOfVideo(parasite, "ko"))
                .extracting(VideoFoodResponse::name, VideoFoodResponse::scene)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("짜파구리", "한우를 넣은 짜파구리 장면"),
                        org.assertj.core.groups.Tuple.tuple("프라이드치킨", "치킨 장면"));
    }

    @Test
    void 번역은_en_zh_ja만_받고_장면이_없는_연결은_건너뛴다() throws IOException {
        importer.importSceneCsv(csv("scene.csv", SCENE_CSV));
        flushAndClear();

        FoodSceneTranslationImportResult result = importer.importTranslationCsv(csv("tr.csv",
                "tmdb_id,food_id,language,scene,source\n"
                        + "496243,F039,en,Yeon-gyo asks for Jjapaguri,machine\n"
                        + "496243,F039,ko,한국어,machine\n"
                        + "496243,F039,ja,,machine\n"
                        + "60957,F039,zh,연결 없는 쌍,machine\n"));
        FoodSceneTranslationImportResult again = importer.importTranslationCsv(csv("tr2.csv",
                "tmdb_id,food_id,language,scene,source\n496243,F039,en,Yeon-gyo asks Chung-sook for Jjapaguri,machine\n"));
        flushAndClear();

        assertThat(result).isEqualTo(new FoodSceneTranslationImportResult(4, 1, 0, 1, 1, 1));
        assertThat(again.updated()).isEqualTo(1);
        assertThat(translationRepository.count()).isEqualTo(1);
    }

    @Test
    void 영상_상세의_음식은_요청_언어_이름과_장면이고_번역이_없으면_한국어다() throws IOException {
        importer.importSceneCsv(csv("scene.csv", SCENE_CSV));
        importer.importTranslationCsv(csv("tr.csv",
                "tmdb_id,food_id,language,scene,source\n496243,F039,en,Yeon-gyo asks for Jjapaguri,machine\n"));
        flushAndClear();

        List<VideoFoodResponse> foods = service.foodsOfVideo(parasite, "en");

        assertThat(foods).hasSize(2);
        assertThat(foods.get(0)).isEqualTo(new VideoFoodResponse(jjapaguri, jjapaguri, "Jjapaguri", "짜파구리",
                null, "Yeon-gyo asks for Jjapaguri", "en"));
        // 프라이드치킨은 영어 이름·장면 번역이 없어 한국어로 대신한다
        assertThat(foods.get(1).name()).isEqualTo("프라이드치킨");
        assertThat(foods.get(1).sceneLanguage()).isEqualTo("ko");
        assertThat(service.foodsOfVideo(goblinStar + 1000, "en")).isEmpty();
    }

    @Test
    void 음식_상세의_작품은_투표_수_많은_순이다() throws IOException {
        importer.importSceneCsv(csv("scene.csv", SCENE_CSV));
        flushAndClear();

        List<FoodVideoResponse> videos = service.videosOfFood(chicken, "en");

        assertThat(videos).extracting(FoodVideoResponse::contentId).containsExactly(parasite, goblinStar);
        assertThat(videos.get(0).title()).isEqualTo("Parasite");
        assertThat(videos.get(0).type()).isEqualTo("MOVIE");
        assertThat(videos.get(0).year()).isEqualTo(2019);
        assertThat(videos.get(1).title()).isEqualTo("별에서 온 그대");
        assertThat(service.videosOfFood(jjapaguri, "en")).extracting(FoodVideoResponse::contentId).containsExactly(parasite);
    }

    private Integer video(Subcategory subcategory, Long tmdbId, String title, int votes, LocalDate released) {
        Content content = em.persist(Content.builder().subcategory(subcategory).tmdbId(tmdbId).build());
        Video video = em.persist(Video.builder().content(content).title(title).voteCount(votes).releaseDate(released).build());
        return video.getContentId();
    }

    private Integer food(Subcategory subcategory, FoodCategory category, String externalId, String name) {
        Content content = em.persist(Content.builder().subcategory(subcategory).build());
        Food food = em.persist(Food.builder().content(content).externalFoodId(externalId).details(new Food.Details(
                name, null, category, 0, false, false, false, false, null, null, null, null, null, null,
                null, null, null, null, null, 10)).build());
        return food.getContentId();
    }

    private Path csv(String name, String body) throws IOException {
        Path file = dir.resolve(name);
        Files.writeString(file, body, StandardCharsets.UTF_8);
        return file;
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }
}
