package com.init.kwave.song.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.service.SongService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "곡", description = "K-Pop · OST 곡")
@RequestMapping("/api/v1/songs")
@RequiredArgsConstructor
public class SongV1Controller {

    private final SongService songService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<SongResponse>>> getSongs() {
        return ResponseEntity.ok(ApiResponse.ok(songService.getSongs()));
    }

    @GetMapping("/{songId}")
    public ResponseEntity<ApiResponse<SongResponse>> getSong(@PathVariable Integer songId) {
        return ResponseEntity.ok(ApiResponse.ok(songService.getSong(songId)));
    }
}
