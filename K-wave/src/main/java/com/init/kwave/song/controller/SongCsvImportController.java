package com.init.kwave.song.controller;

import com.init.kwave.song.service.SongCsvImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Path;

@RestController
@RequestMapping("/api/v1/import/songs")
@RequiredArgsConstructor
public class SongCsvImportController {

    private final SongCsvImportService songCsvImportService;

    @PostMapping
    public ResponseEntity<String> importSong(
            @RequestParam String path
    ) {
        songCsvImportService.importSongCsv(Path.of(path));
        return ResponseEntity.ok("Song CSV imported");
    }
}