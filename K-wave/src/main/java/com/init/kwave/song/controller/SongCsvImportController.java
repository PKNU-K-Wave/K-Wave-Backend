package com.init.kwave.song.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.song.dto.SongBulkImportResult;
import com.init.kwave.song.dto.SongGenreImportResult;
import com.init.kwave.song.service.SongCsvImportService;
import com.init.kwave.song.service.SongGenreCsvImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Path;

@RestController
@RequestMapping("/api/v1/import/songs")
@RequiredArgsConstructor
public class SongCsvImportController {

    private final SongCsvImportService songCsvImportService;
    private final SongGenreCsvImportService songGenreCsvImportService;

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

    // 곡 장르·분위기 적재 (k_music_genre.csv, 곡·OST 적재 이후에 호출)
    @PostMapping("/genre")
    public ResponseEntity<ApiResponse<SongGenreImportResult>> importSongGenreCsv(
            @RequestParam String path
    ) {
        SongGenreImportResult result = songGenreCsvImportService.importGenreCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "곡 장르·분위기 CSV 적재 완료"));
    }
}