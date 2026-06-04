package com.init.kwave.artist.controller;

import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.artist.dto.MemberResponse;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.song.dto.SongResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/artists")
@RequiredArgsConstructor
public class ArtistController {

    private final ArtistService artistService;

    /** 아티스트 목록 조회 **/
    @GetMapping
    public List<ArtistResponse> getArtists() {
        return artistService.getArtists();
    }

    /** 아티스트 상세 조회 **/
    @GetMapping("/{artistId}")
    public ArtistResponse getArtist(
            @PathVariable Integer artistId
    ) {
        return artistService.getArtist(artistId);
    }

    /** 아티스트 멤버 조회 **/
    @GetMapping("/{artistId}/members")
    public List<MemberResponse> getMembers(
            @PathVariable Integer artistId
    ) {
        return artistService.getMembers(artistId);
    }

    /** 아티스트 대표곡 조회 **/
    @GetMapping("/{artistId}/songs")
    public List<SongResponse> getSongs(
            @PathVariable Integer artistId
    ) {
        return artistService.getSongs(artistId);
    }
}