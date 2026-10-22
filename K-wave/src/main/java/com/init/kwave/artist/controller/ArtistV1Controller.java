package com.init.kwave.artist.controller;

import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.artist.dto.MemberResponse;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.song.dto.SongResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "아티스트", description = "아티스트와 멤버")
@RequestMapping("/api/v1/artists")
@RequiredArgsConstructor
public class ArtistV1Controller {

    private final ArtistService artistService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<ArtistResponse>>> getArtists() {
        return ResponseEntity.ok(ApiResponse.ok(artistService.getArtists()));
    }

    @GetMapping("/{artistId}")
    public ResponseEntity<ApiResponse<ArtistResponse>> getArtist(@PathVariable Integer artistId) {
        return ResponseEntity.ok(ApiResponse.ok(artistService.getArtist(artistId)));
    }

    @GetMapping("/{artistId}/members")
    public ResponseEntity<ApiResponse<List<MemberResponse>>> getMembers(@PathVariable Integer artistId) {
        return ResponseEntity.ok(ApiResponse.ok(artistService.getMembers(artistId)));
    }

    @GetMapping("/{artistId}/songs")
    public ResponseEntity<ApiResponse<List<SongResponse>>> getSongs(@PathVariable Integer artistId) {
        return ResponseEntity.ok(ApiResponse.ok(artistService.getSongs(artistId)));
    }
}
