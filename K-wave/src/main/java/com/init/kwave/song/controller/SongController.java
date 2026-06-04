package com.init.kwave.song.controller;

import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.service.SongService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/songs")
@RequiredArgsConstructor
public class SongController {

    private final SongService songService;

    /** 노래 상세 조회 **/
    @GetMapping("/{songId}")
    public SongResponse getSong(
            @PathVariable Integer songId
    ) {
        return songService.getSong(songId);
    }
}