package com.init.kwave.artist.service;

import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.artist.dto.MemberResponse;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.artist.repository.MemberRepository;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.repository.SongRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArtistService {

    private final ArtistRepository artistRepository;
    private final MemberRepository memberRepository;
    private final SongRepository songRepository;

    /** 아티스트 목록을 페이지 단위로 조회한다 **/
    public Page<ArtistResponse> getArtists(Pageable pageable) {
        return artistRepository.findAll(pageable)
                .map(ArtistResponse::from);
    }

    /** 아티스트 상세 조회 **/
    public ArtistResponse getArtist(Integer artistId) {

        Artist artist = artistRepository.findById(artistId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 아티스트입니다."));

        return ArtistResponse.from(artist);
    }

    /** 아티스트의 멤버 목록 조회 **/
    /** 솔로아티스트의 멤버 조회 시 Exception 발생 **/
    public List<MemberResponse> getMembers(Integer artistId) {

        Artist artist = artistRepository.findById(artistId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 아티스트입니다."));

        if (!artist.getIsGroup()) {
            throw new IllegalStateException("솔로 아티스트는 멤버가 없습니다.");
        }

        return memberRepository.findByArtistArtistId(artistId)
                .stream()
                .map(MemberResponse::from)
                .toList();
    }

    /** 특정 아티스트의 대표곡 목록 조회 **/
    public List<SongResponse> getSongs(Integer artistId) {
        return songRepository.findByArtistArtistId(artistId)
                .stream()
                .map(SongResponse::from)
                .toList();
    }
}
