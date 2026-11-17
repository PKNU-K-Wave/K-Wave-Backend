package com.init.kwave.artist;

import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.artist.repository.ArtistTranslationRepository;
import com.init.kwave.artist.repository.MemberRepository;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.content.entity.Category;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.song.repository.SongRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

// 소속사 필터·같은 소속사·세대 대표 아티스트를 H2 에서 실제 쿼리로 확인한다
@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:agency;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class AgencyArtistQueryTest {

    @Autowired TestEntityManager em;
    @Autowired ArtistRepository artistRepository;
    private ArtistService service;
    private Subcategory subcategory;

    private Artist bts;
    private Artist txt;
    private Artist seventeen;
    private Artist newJeans;
    private Artist illit;
    private Artist exo;
    private Artist noAgency;

    @BeforeEach
    void setUp() {
        service = new ArtistService(artistRepository, mock(MemberRepository.class), mock(SongRepository.class),
                mock(ArtistTranslationRepository.class), mock(TranslatedTitleLoader.class));
        bts = artist("BTS", "빅히트뮤직(HYBE)", "3세대", 900);
        txt = artist("TXT", "빅히트뮤직(HYBE)", "4세대", 300);
        seventeen = artist("SEVENTEEN", "플레디스엔터테인먼트(HYBE)", "3세대", 500);
        newJeans = artist("NewJeans", "ADOR", "4세대", 800);
        illit = artist("ILLIT", " BELIFT LAB(HYBE) ", "5세대", null);
        exo = artist("EXO", "SM엔터테인먼트", "3세대", 700);
        noAgency = artist("Singer", null, null, 100);
        em.flush();
        em.clear();
    }

    @Test
    void HYBE_로_거르면_꼬리표_없는_레이블까지_계열_전체가_나온다() {
        var page = service.getArtists(PageRequest.of(0, 20, Sort.by("artistId")), null, "HYBE", "ko");

        assertThat(page.getContent()).extracting(ArtistResponse::name)
                .containsExactly("BTS", "TXT", "SEVENTEEN", "NewJeans", "ILLIT");
        assertThat(page.getContent()).extracting(ArtistResponse::agencyGroup).containsOnly("HYBE");
    }

    @Test
    void 레이블_원문으로_거르면_그_레이블만_나오고_세대와_함께_쓸_수_있다() {
        var label = service.getArtists(PageRequest.of(0, 20, Sort.by("artistId")), null, "빅히트뮤직(HYBE)", "ko");
        var withGeneration = service.getArtists(PageRequest.of(0, 20, Sort.by("artistId")), "3세대", "HYBE", "ko");
        var sm = service.getArtists(PageRequest.of(0, 20, Sort.by("artistId")), null, "SM엔터테인먼트", "ko");

        assertThat(label.getContent()).extracting(ArtistResponse::name).containsExactly("BTS", "TXT");
        assertThat(withGeneration.getContent()).extracting(ArtistResponse::name).containsExactly("BTS", "SEVENTEEN");
        assertThat(sm.getContent()).extracting(ArtistResponse::name).containsExactly("EXO");
        assertThat(sm.getContent().get(0).agencyGroup()).isEqualTo("SM엔터테인먼트");
    }

    @Test
    void 같은_소속사는_같은_레이블을_먼저_채우고_남은_자리를_계열_인기순으로_채운다() {
        var result = service.getSameAgencyArtists(txt.getArtistId(), 10, "ko");

        // 같은 레이블 BTS → 계열 NewJeans(800) · SEVENTEEN(500) · ILLIT(청취자 없음, 뒤로). 본인·SM·소속사 없는 아티스트 제외
        assertThat(result).extracting(ArtistResponse::name)
                .containsExactly("BTS", "NewJeans", "SEVENTEEN", "ILLIT");
    }

    @Test
    void 같은_소속사는_limit_까지만_자른다() {
        assertThat(service.getSameAgencyArtists(txt.getArtistId(), 2, "ko"))
                .extracting(ArtistResponse::name).containsExactly("BTS", "NewJeans");
        assertThat(service.getSameAgencyArtists(txt.getArtistId(), 1, "ko"))
                .extracting(ArtistResponse::name).containsExactly("BTS");
    }

    @Test
    void 그룹사에_안_묶인_소속사는_같은_레이블만_소속사_없으면_빈_목록() {
        artist("Red Velvet", "SM엔터테인먼트", "3세대", 400);
        em.flush();

        assertThat(service.getSameAgencyArtists(exo.getArtistId(), 10, "ko"))
                .extracting(ArtistResponse::name).containsExactly("Red Velvet");
        assertThat(service.getSameAgencyArtists(noAgency.getArtistId(), 10, "ko")).isEmpty();
    }

    @Test
    void 세대_대표_아티스트는_인기순이고_전체_수를_함께_준다() {
        var third = service.getPopularArtistsOfGeneration("3세대", 2, "ko");

        assertThat(third.getTotalElements()).isEqualTo(3);
        assertThat(third.getContent()).extracting(ArtistResponse::name).containsExactly("BTS", "EXO");
        assertThat(service.getPopularArtistsOfGeneration("1세대", 5, "ko").getTotalElements()).isZero();
    }

    private Artist artist(String name, String agency, String generation, Integer listeners) {
        Artist artist = Artist.builder().content(content()).name(name).externalArtistId(name)
                .isGroup(true).agency(agency).generation(generation).build();
        artist.updateLastfmListeners(listeners);
        return em.persist(artist);
    }

    private Content content() {
        if (subcategory == null) {
            Category category = em.persist(Category.builder().code("MUSIC").build());
            subcategory = em.persist(Subcategory.builder().category(category).code("SONG").build());
        }
        return em.persist(Content.builder().subcategory(subcategory).build());
    }
}
