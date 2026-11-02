package com.init.kwave.song.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.content.dto.PopularityImportResult;
import com.init.kwave.song.dto.SongBulkImportResult;
import com.init.kwave.song.dto.SongGenreImportResult;
import com.init.kwave.song.service.SongCsvImportService;
import com.init.kwave.song.service.SongGenreCsvImportService;
import com.init.kwave.song.service.SongPopularityCsvImportService;
import com.init.kwave.song.service.SongTranslationCsvImportService;
import com.init.kwave.content.dto.TitleTranslationImportResult;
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
    private final SongTranslationCsvImportService songTranslationCsvImportService;
    private final SongPopularityCsvImportService songPopularityCsvImportService;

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

    // 곡 제목 번역(en/zh/ja) 적재 (k_song_translation.csv, 곡·OST 적재 이후에 호출)
    @PostMapping("/translations")
    public ResponseEntity<ApiResponse<TitleTranslationImportResult>> importSongTranslationCsv(
            @RequestParam String path
    ) {
        TitleTranslationImportResult result = songTranslationCsvImportService.importTranslationCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "곡 제목 번역 CSV 적재 완료"));
    }

    // 곡 인기 지표 적재 (k_song_popularity.csv, Last.fm 청취자 수, 곡 적재 이후에 호출. CSV 에 없는 곡은 비움)
    @PostMapping("/popularity")
    public ResponseEntity<ApiResponse<PopularityImportResult>> importSongPopularityCsv(
            @RequestParam String path
    ) {
        PopularityImportResult result = songPopularityCsvImportService.importPopularityCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "곡 인기 지표 CSV 적재 완료"));
    }
}
