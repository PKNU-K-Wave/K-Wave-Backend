package com.init.kwave.artist;

import com.init.kwave.artist.dto.MemberImportResult;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.entity.Member;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.artist.repository.MemberRepository;
import com.init.kwave.artist.service.MemberCsvImportService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberCsvImportServiceTest {

    private static final String HEADER = "artist_id,member_order,name,name_en,is_former,"
            + "photo_url,photo_source,photo_author,photo_license,photo_page\n";

    @Mock
    private ArtistRepository artistRepository;
    @Mock
    private MemberRepository memberRepository;

    @InjectMocks
    private MemberCsvImportService service;

    @TempDir
    Path tempDir;

    @Test
    void 새_멤버는_만들고_있던_멤버는_덮어쓰고_CSV_에서_빠진_멤버는_지운다() throws IOException {
        Artist bts = artist(22, "A0022", true);
        when(artistRepository.findAll()).thenReturn(List.of(bts));
        Member jimin = Member.builder().artist(bts).name("지민").build();
        Member leftOver = Member.builder().artist(bts).name("빅히트").build();
        when(memberRepository.findByArtistArtistId(22)).thenReturn(List.of(jimin, leftOver));

        MemberImportResult result = service.importMemberCsv(writeCsv(HEADER + """
                A0022,1,뷔,V,N,https://img/v.jpg,Spotify,,,https://open.spotify.com/artist/v
                A0022,2,지민,Jimin,N,https://img/jimin.jpg,위키미디어 공용,작성자,CC BY 4.0,https://commons/jimin
                """));

        assertThat(result).isEqualTo(new MemberImportResult(2, 1, 1, 1, 0, 0, 0, 0, 0));
        assertThat(jimin.getNameEn()).isEqualTo("Jimin");
        assertThat(jimin.getMemberOrder()).isEqualTo(2);
        assertThat(jimin.getPhotoAuthor()).isEqualTo("작성자");
        assertThat(jimin.getPhotoLicense()).isEqualTo("CC BY 4.0");

        ArgumentCaptor<Member> saved = ArgumentCaptor.forClass(Member.class);
        verify(memberRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("뷔");
        assertThat(saved.getValue().getMemberOrder()).isEqualTo(1);
        assertThat(saved.getValue().getIsFormer()).isFalse();
        assertThat(saved.getValue().getPhotoSource()).isEqualTo("Spotify");
        verify(memberRepository).deleteAll(List.of(leftOver));
    }

    @Test
    void 솔로로_들어간_아티스트에_멤버가_생기면_그룹으로_바꾸고_전_멤버를_표시한다() throws IOException {
        Artist sechsKies = artist(162, "A0162", false);
        when(artistRepository.findAll()).thenReturn(List.of(sechsKies));
        when(memberRepository.findByArtistArtistId(162)).thenReturn(List.of());
        List<Member> saved = new ArrayList<>();
        when(memberRepository.save(any(Member.class))).thenAnswer(invocation -> {
            saved.add(invocation.getArgument(0));
            return invocation.getArgument(0);
        });

        MemberImportResult result = service.importMemberCsv(writeCsv(HEADER + """
                A0162,1,은지원,EUN JIWON,N,,,,,
                A0162,2,강성훈,Kang Sung-hoon,Y,,,,,
                """));

        assertThat(result.markedAsGroup()).isEqualTo(1);
        verify(sechsKies).markAsGroup();
        assertThat(saved).extracting(Member::getIsFormer).containsExactly(false, true);
        assertThat(saved.get(0).getPhotoUrl()).isNull();
        verify(memberRepository, never()).deleteAll(anyCollection());
    }

    @Test
    void 모르는_아티스트_이름_빈칸_같은_이름_반복은_건너뛰고_순서가_비면_CSV_순서를_쓴다() throws IOException {
        Artist twice = artist(5, "A0005", true);
        when(artistRepository.findAll()).thenReturn(List.of(twice));
        when(memberRepository.findByArtistArtistId(5)).thenReturn(List.of());
        List<Member> saved = new ArrayList<>();
        when(memberRepository.save(any(Member.class))).thenAnswer(invocation -> {
            saved.add(invocation.getArgument(0));
            return invocation.getArgument(0);
        });

        MemberImportResult result = service.importMemberCsv(writeCsv(HEADER + """
                A0005,,나연,NAYEON,N,,,,,
                A0005,,정연,JEONGYEON,N,,,,,
                A0005,3,나연,NAYEON,N,,,,,
                A0999,1,누구,WHO,N,,,,,
                A0005,4,,EMPTY,N,,,,,
                """));

        assertThat(result).isEqualTo(new MemberImportResult(5, 2, 0, 0, 0, 1, 2, 0, 0));
        verify(memberRepository, times(2)).save(any(Member.class));
        assertThat(saved).extracting(Member::getMemberOrder).containsExactly(1, 2);
    }

    private static Artist artist(int id, String externalId, boolean group) {
        Artist artist = mock(Artist.class);
        when(artist.getArtistId()).thenReturn(id);
        when(artist.getExternalArtistId()).thenReturn(externalId);
        when(artist.getIsGroup()).thenReturn(group);
        return artist;
    }

    private Path writeCsv(String content) throws IOException {
        Path path = tempDir.resolve("k_music_member.csv");
        Files.writeString(path, "﻿" + content, StandardCharsets.UTF_8);
        return path;
    }
}
