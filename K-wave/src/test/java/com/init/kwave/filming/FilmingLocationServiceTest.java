package com.init.kwave.filming;

import com.init.kwave.filming.dto.FilmingLocationResponse;
import com.init.kwave.filming.entity.FilmingLocation;
import com.init.kwave.filming.entity.FilmingLocationTranslation;
import com.init.kwave.filming.repository.FilmingLocationRepository;
import com.init.kwave.filming.repository.FilmingLocationTranslationRepository;
import com.init.kwave.filming.service.FilmingLocationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// #173: 작품 상세 촬영지 — 사진 있는 곳 먼저, 요청 언어 번역, 없으면 한국어로 돌려주는지 H2 에서 확인한다
@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:filminglookup;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class FilmingLocationServiceTest {

    private static final int GOBLIN = 1499;

    @Autowired TestEntityManager em;
    @Autowired FilmingLocationRepository locationRepository;
    @Autowired FilmingLocationTranslationRepository translationRepository;

    private FilmingLocationService service;

    @BeforeEach
    void setUp() {
        FilmingLocation beach = em.persist(new FilmingLocation(GOBLIN, "영진해변 방사제", "강원", "도깨비를 처음 소환하는 장면",
                37.86, 128.84, null, "https://maps/beach", 1));
        FilmingLocation farm = em.persist(new FilmingLocation(GOBLIN, "학원농장", "전북", "첫 키스 장면",
                35.37, 126.54, "https://tong.visitkorea.or.kr/farm.jpg", "https://maps/farm", 2));
        FilmingLocation bookstore = em.persist(new FilmingLocation(GOBLIN, "한미서점", "인천", null,
                null, null, null, "https://maps/bookstore", 3));
        em.persist(new FilmingLocation(999, "다른 작품 장소", "서울", "x", null, null, null, "https://maps/x", 1));
        em.persist(new FilmingLocationTranslation(beach.getLocationId(), "en", "Yeongjin Beach breakwater",
                "Gangwon-do", "Eun-tak summons the goblin for the first time", "machine"));
        em.persist(new FilmingLocationTranslation(farm.getLocationId(), "en", "Hagwon Farm", "Jeonbuk-do", null, "machine"));
        em.persist(new FilmingLocationTranslation(bookstore.getLocationId(), "en", "Hanmi Bookstore", null, null, "machine"));
        em.flush();
        em.clear();
        service = new FilmingLocationService(locationRepository, translationRepository);
    }

    @Test
    void 사진_있는_곳이_먼저_오고_요청_언어_이름_지역_장면을_붙인다() {
        List<FilmingLocationResponse> places = service.locationsOfVideo(GOBLIN, "en");

        assertThat(places).extracting(FilmingLocationResponse::nameKo)
                .containsExactly("학원농장", "영진해변 방사제", "한미서점");
        assertThat(places.get(1)).isEqualTo(new FilmingLocationResponse("Yeongjin Beach breakwater", "영진해변 방사제",
                "Gangwon-do", "Eun-tak summons the goblin for the first time", "en", null, "https://maps/beach"));
    }

    @Test
    void 번역에_빠진_칸은_한국어로_채우고_장면_언어를_알려_준다() {
        List<FilmingLocationResponse> places = service.locationsOfVideo(GOBLIN, "en");

        FilmingLocationResponse farm = places.get(0);
        assertThat(farm.name()).isEqualTo("Hagwon Farm");
        assertThat(farm.scene()).isEqualTo("첫 키스 장면");
        assertThat(farm.sceneLanguage()).isEqualTo("ko");
        assertThat(farm.imageUrl()).isEqualTo("https://tong.visitkorea.or.kr/farm.jpg");
        FilmingLocationResponse bookstore = places.get(2);
        assertThat(bookstore.region()).isEqualTo("인천");
        assertThat(bookstore.scene()).isNull();
        assertThat(bookstore.sceneLanguage()).isNull();
    }

    @Test
    void 번역이_없는_언어와_한국어_요청은_한국어로_돌려준다() {
        for (String language : List.of("ja", "ko")) {
            FilmingLocationResponse beach = service.locationsOfVideo(GOBLIN, language).get(1);
            assertThat(beach).isEqualTo(new FilmingLocationResponse("영진해변 방사제", "영진해변 방사제", "강원",
                    "도깨비를 처음 소환하는 장면", "ko", null, "https://maps/beach"));
        }
    }

    @Test
    void 촬영지가_없는_작품은_빈_목록() {
        assertThat(service.locationsOfVideo(12345, "en")).isEmpty();
    }
}
