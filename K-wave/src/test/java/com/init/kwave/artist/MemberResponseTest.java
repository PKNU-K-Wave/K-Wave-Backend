package com.init.kwave.artist;

import com.init.kwave.artist.dto.MemberResponse;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.entity.Member;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MemberResponseTest {

    @Test
    void 사진_출처_고정_문구는_요청_언어로_바꾸고_라이선스_이름은_그대로다() {
        Member wikimedia = member("위키미디어 공용", "CC BY 4.0");

        assertThat(MemberResponse.from(wikimedia, "en").photoSource()).isEqualTo("Wikimedia Commons");
        assertThat(MemberResponse.from(wikimedia, "ja").photoSource()).isEqualTo("ウィキメディア・コモンズ");
        assertThat(MemberResponse.from(wikimedia, "zh").photoSource()).isEqualTo("维基共享资源");
        assertThat(MemberResponse.from(wikimedia, "en").photoLicense()).isEqualTo("CC BY 4.0");
        assertThat(MemberResponse.from(wikimedia, "ko").photoSource()).isEqualTo("위키미디어 공용");
    }

    @Test
    void Spotify_Deezer_제공_문구를_요청_언어로_바꾼다() {
        assertThat(MemberResponse.from(member("Spotify", "Spotify 제공"), "en").photoLicense()).isEqualTo("Courtesy of Spotify");
        assertThat(MemberResponse.from(member("Spotify", "Spotify 제공"), "ja").photoLicense()).isEqualTo("Spotify提供");
        assertThat(MemberResponse.from(member("Deezer", "Deezer 제공"), "zh").photoLicense()).isEqualTo("由Deezer提供");
        assertThat(MemberResponse.from(member("Spotify", "Spotify 제공"), "ko").photoLicense()).isEqualTo("Spotify 제공");
        assertThat(MemberResponse.from(member(null, null), "en").photoSource()).isNull();
    }

    @Test
    void 솔로_아티스트가_이어져_있으면_그_ID_를_없으면_null_을_준다() {
        Member taeyeon = member(null, null);
        Artist solo = mock(Artist.class);
        when(solo.getArtistId()).thenReturn(39);
        when(taeyeon.getSoloArtist()).thenReturn(solo);

        assertThat(MemberResponse.from(taeyeon, "ko").soloArtistId()).isEqualTo(39);
        assertThat(MemberResponse.from(member(null, null), "ko").soloArtistId()).isNull();
    }

    private static Member member(String photoSource, String photoLicense) {
        Member member = mock(Member.class);
        when(member.getName()).thenReturn("카리나");
        when(member.getPhotoSource()).thenReturn(photoSource);
        when(member.getPhotoLicense()).thenReturn(photoLicense);
        return member;
    }
}
