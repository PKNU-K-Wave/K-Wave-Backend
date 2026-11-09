package com.init.kwave.artist;

import com.init.kwave.artist.dto.MemberResponse;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.entity.Member;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.artist.repository.ArtistTranslationRepository;
import com.init.kwave.artist.repository.MemberRepository;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.song.repository.SongRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArtistServiceMemberTest {

    private static final int ARTIST_ID = 22;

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

    @Test
    void ko_는_한글_활동명_다른_언어는_영문_활동명을_쓰고_영문이_없으면_한글로_대신한다() {
        group(true);
        when(memberRepository.findByArtistArtistIdOrderByMemberOrderAscMemberIdAsc(ARTIST_ID)).thenReturn(List.of(
                member("뷔", "V", 1, false), member("정국", null, 2, false)));

        assertThat(artistService.getMembers(ARTIST_ID, "ko", true))
                .extracting(MemberResponse::name).containsExactly("뷔", "정국");
        List<MemberResponse> english = artistService.getMembers(ARTIST_ID, "en", true);
        assertThat(english).extracting(MemberResponse::name).containsExactly("V", "정국");
        assertThat(english.get(0).nameKo()).isEqualTo("뷔");
        assertThat(english.get(0).memberOrder()).isEqualTo(1);
    }

    @Test
    void includeFormer_가_false_면_현재_멤버만_돌려준다() {
        group(true);
        when(memberRepository.findByArtistArtistIdOrderByMemberOrderAscMemberIdAsc(ARTIST_ID)).thenReturn(List.of(
                member("은지원", "EUN JIWON", 1, false), member("강성훈", "Kang Sung-hoon", 2, true)));

        assertThat(artistService.getMembers(ARTIST_ID, "ko", false))
                .extracting(MemberResponse::name).containsExactly("은지원");
        assertThat(artistService.getMembers(ARTIST_ID, "ko", true))
                .extracting(MemberResponse::isFormer).containsExactly(false, true);
    }

    @Test
    void 솔로_아티스트는_예외_대신_빈_목록을_돌려준다() {
        group(false);

        assertThat(artistService.getMembers(ARTIST_ID, "en", true)).isEmpty();
        verify(memberRepository, never()).findByArtistArtistIdOrderByMemberOrderAscMemberIdAsc(ARTIST_ID);
    }

    private void group(boolean isGroup) {
        Artist artist = mock(Artist.class);
        when(artist.getIsGroup()).thenReturn(isGroup);
        when(artistRepository.findById(ARTIST_ID)).thenReturn(Optional.of(artist));
    }

    private static Member member(String name, String nameEn, int order, boolean former) {
        return Member.builder().name(name)
                .details(new Member.Details(nameEn, order, former, null, null, null, null, null))
                .build();
    }
}
