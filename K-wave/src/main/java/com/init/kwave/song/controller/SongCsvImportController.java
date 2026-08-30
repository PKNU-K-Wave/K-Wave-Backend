package com.init.kwave.song.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.song.dto.SongBulkImportResult;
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

    // CSV 전체 적재 (song)
    @PostMapping("/base")
    public ResponseEntity<ApiResponse<SongBulkImportResult>> importAllSongCsv(
            @RequestParam String path
    ) {
        SongBulkImportResult result = songCsvImportService.importAllSongCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "Song CSV 전체 적재 완료"));
    }
}