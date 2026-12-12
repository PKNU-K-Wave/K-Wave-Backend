package com.init.kwave.artist;

import com.init.kwave.artist.dto.MemberResponse;
import com.init.kwave.artist.dto.SoloGroupResponse;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.entity.Member;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.artist.repository.ArtistTranslationRepository;
import com.init.kwave.artist.repository.MemberRepository;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.song.repository.SongRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import jakarta.persistence.EntityNotFoundException;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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

    @Test
    void 솔로_아티스트의_원래_그룹을_요청_언어_이름과_그_그룹에서의_활동명으로_돌려준다() {
        int hyunaId = 603;
        when(artistRepository.existsById(hyunaId)).thenReturn(true);
        Member wonderGirls = member(groupArtist(13, "원더걸스", 113), "현아", "HyunA", 5, true);
        Member fourMinute = member(groupArtist(174, "포미닛", 274), "현아", "HyunA", 2, false);
        when(memberRepository.findBySoloArtistArtistIdOrderByMemberIdAsc(hyunaId)).thenReturn(List.of(wonderGirls, fourMinute));
        when(translatedTitleLoader.titles(List.of(113, 274), "en")).thenReturn(Map.of(113, "Wonder Girls"));

        List<SoloGroupResponse> groups = artistService.getSoloGroups(hyunaId, "en");

        assertThat(groups).extracting(SoloGroupResponse::artistId).containsExactly(13, 174);
        // 번역이 없으면 한국어 그룹 이름
        assertThat(groups).extracting(SoloGroupResponse::name).containsExactly("Wonder Girls", "포미닛");
        assertThat(groups).extracting(SoloGroupResponse::memberName).containsExactly("HyunA", "HyunA");
        assertThat(groups).extracting(SoloGroupResponse::isFormer).containsExactly(true, false);
    }

    @Test
    void 이어진_그룹이_없으면_빈_목록이고_없는_아티스트는_예외다() {
        when(artistRepository.existsById(38)).thenReturn(true);
        when(memberRepository.findBySoloArtistArtistIdOrderByMemberIdAsc(38)).thenReturn(List.of());
        when(artistRepository.existsById(999)).thenReturn(false);

        assertThat(artistService.getSoloGroups(38, "ko")).isEmpty();
        verifyNoInteractions(translatedTitleLoader);
        assertThatThrownBy(() -> artistService.getSoloGroups(999, "ko")).isInstanceOf(EntityNotFoundException.class);
    }

    private static Artist groupArtist(int artistId, String name, int contentId) {
        Content content = mock(Content.class);
        when(content.getContentId()).thenReturn(contentId);
        Artist artist = mock(Artist.class);
        when(artist.getArtistId()).thenReturn(artistId);
        // 번역 이름이 없을 때만 읽는다
        lenient().when(artist.getName()).thenReturn(name);
        when(artist.getContent()).thenReturn(content);
        return artist;
    }

    private static Member member(Artist group, String name, String nameEn, int order, boolean former) {
        return Member.builder().artist(group).name(name)
                .details(new Member.Details(nameEn, order, former, null, null, null, null, null))
                .build();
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
