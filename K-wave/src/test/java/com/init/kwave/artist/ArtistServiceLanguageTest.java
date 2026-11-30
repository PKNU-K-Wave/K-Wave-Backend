package com.init.kwave.artist;

import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.entity.ArtistTranslation;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.artist.repository.ArtistTranslationRepository;
import com.init.kwave.artist.repository.MemberRepository;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.song.repository.SongRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
// 공통 원문 값은 번역이 있는 테스트에서는 쓰이지 않으므로 느슨하게 둔다
@MockitoSettings(strictness = Strictness.LENIENT)
class ArtistServiceLanguageTest {

    private static final int ARTIST_ID = 22;
    private static final int CONTENT_ID = 80;

    @Mock
    private ArtistRepository artistRepository;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private SongRepository songRepository;

    @Mock
    private ArtistTranslationRepository artistTranslationRepository;

    @Mock
    private TranslatedTitleLoader translatedTitleLoader;

    @InjectMocks
    private ArtistService artistService;

    @BeforeEach
    void setUp() {
        Content content = mock(Content.class);
        when(content.getContentId()).thenReturn(CONTENT_ID);
        Artist artist = mock(Artist.class);
        when(artist.getArtistId()).thenReturn(ARTIST_ID);
        when(artist.getContent()).thenReturn(content);
        when(artist.getName()).thenReturn("방탄소년단");
        when(artist.getDescription()).thenReturn("방탄소년단은 7인조 보이그룹이다.");
        when(artist.getFandomName()).thenReturn("현재준비중");
        when(artist.getFandomCulture()).thenReturn("팬덤 문화");
        when(artistRepository.findById(ARTIST_ID)).thenReturn(Optional.of(artist));
    }

    @Test
    void 번역이_있으면_이름_소개_팬덤을_요청_언어로_돌려준다() {
        when(translatedTitleLoader.titles(List.of(CONTENT_ID), "en")).thenReturn(Map.of(CONTENT_ID, "BTS"));
        when(artistTranslationRepository.findByArtistIdInAndLanguage(List.of(ARTIST_ID), "en")).thenReturn(List.of(
                translation("BTS is a seven-member boy group.", "ARMY", "ARMY is the fandom of BTS.")));

        ArtistResponse response = artistService.getArtist(ARTIST_ID, "en");

        assertThat(response.name()).isEqualTo("BTS");
        assertThat(response.resolvedLanguage()).isEqualTo("en");
        assertThat(response.description()).isEqualTo("BTS is a seven-member boy group.");
        assertThat(response.fandomName()).isEqualTo("ARMY");
        assertThat(response.fandomCulture()).isEqualTo("ARMY is the fandom of BTS.");
    }

    @Test
    void 공식_팬덤명이_없으면_번역_언어에서는_원문_대신_null() {
        when(translatedTitleLoader.titles(List.of(CONTENT_ID), "ja")).thenReturn(Map.of(CONTENT_ID, "BTS"));
        when(artistTranslationRepository.findByArtistIdInAndLanguage(List.of(ARTIST_ID), "ja"))
                .thenReturn(List.of(translation("紹介", null, "ファンダム文化")));

        ArtistResponse response = artistService.getArtist(ARTIST_ID, "ja");

        assertThat(response.fandomName()).isNull();
    }

    @Test
    void 번역이_없으면_한국어로_대신_보여주고_resolvedLanguage는_ko() {
        when(translatedTitleLoader.titles(List.of(CONTENT_ID), "zh")).thenReturn(Map.of());
        when(artistTranslationRepository.findByArtistIdInAndLanguage(List.of(ARTIST_ID), "zh")).thenReturn(List.of());

        ArtistResponse response = artistService.getArtist(ARTIST_ID, "zh");

        assertThat(response.name()).isEqualTo("방탄소년단");
        assertThat(response.resolvedLanguage()).isEqualTo("ko");
        assertThat(response.description()).isEqualTo("방탄소년단은 7인조 보이그룹이다.");
    }

    @Test
    void 한국어_요청이면_원문을_그대로_돌려주고_번역을_조회하지_않는다() {
        when(translatedTitleLoader.titles(List.of(CONTENT_ID), "ko")).thenReturn(Map.of());

        ArtistResponse response = artistService.getArtist(ARTIST_ID, "ko");

        assertThat(response.name()).isEqualTo("방탄소년단");
        assertThat(response.fandomName()).isEqualTo("현재준비중");
        assertThat(response.resolvedLanguage()).isEqualTo("ko");
        verify(artistTranslationRepository, never()).findByArtistIdInAndLanguage(anyList(), anyString());
    }

    @Test
    void 없는_아티스트를_조회하면_EntityNotFoundException으로_404가_된다() {
        assertThatThrownBy(() -> artistService.getArtist(999, "en"))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> artistService.getMembers(999, "en", true))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> artistService.getSameAgencyArtists(999, 5, "en"))
                .isInstanceOf(EntityNotFoundException.class);
    }

    private ArtistTranslation translation(String description, String fandomName, String fandomCulture) {
        return ArtistTranslation.builder()
                .artistId(ARTIST_ID).language("en")
                .description(description).fandomName(fandomName).fandomCulture(fandomCulture)
                .build();
    }
}
