package com.init.kwave.artist.controller;

import com.init.kwave.content.dto.PopularityImportResult;
import com.init.kwave.artist.dto.ArtistBulkImportResult;
import com.init.kwave.artist.dto.ArtistTranslationImportResult;
import com.init.kwave.artist.service.ArtistCsvImportService;
import com.init.kwave.artist.service.ArtistNameTranslationCsvImportService;
import com.init.kwave.artist.service.ArtistPopularityCsvImportService;
import com.init.kwave.artist.service.ArtistTranslationCsvImportService;
import com.init.kwave.artist.service.MemberCsvImportService;
import com.init.kwave.artist.dto.MemberImportResult;
import com.init.kwave.content.dto.TitleTranslationImportResult;
import com.init.kwave.common.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Path;

@RestController
@RequestMapping("/api/v1/import/artists")
@RequiredArgsConstructor
public class ArtistCsvImportController {

    private final ArtistCsvImportService artistCsvImportService;
    private final ArtistNameTranslationCsvImportService artistNameTranslationCsvImportService;
    private final ArtistTranslationCsvImportService artistTranslationCsvImportService;
    private final ArtistPopularityCsvImportService artistPopularityCsvImportService;
    private final MemberCsvImportService memberCsvImportService;

    @PostMapping
    public ResponseEntity<String> importArtist(
            @RequestParam String path
    ) {
        artistCsvImportService.importArtistCsv(Path.of(path));
        return ResponseEntity.ok("Artist CSV imported");
    }

    // CSV 전체 적재 (artist + member)
    @PostMapping("/base")
    public ResponseEntity<ApiResponse<ArtistBulkImportResult>> importAllArtistCsv(
            @RequestParam String path
    ) {
        ArtistBulkImportResult result = artistCsvImportService.importAllArtistCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "Artist CSV 전체 적재 완료"));
    }

    // 아티스트 이름 번역(en/zh/ja) 적재 (k_artist_name_translation.csv, 아티스트 적재 이후에 호출)
    @PostMapping("/translations")
    public ResponseEntity<ApiResponse<TitleTranslationImportResult>> importArtistNameTranslationCsv(
            @RequestParam String path
    ) {
        TitleTranslationImportResult result = artistNameTranslationCsvImportService.importTranslationCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "아티스트 이름 번역 CSV 적재 완료"));
    }

    // 아티스트 소개·팬덤 번역(en/zh/ja) 적재 (k_artist_translation.csv, AI 번역, 아티스트 적재 이후에 호출)
    @PostMapping("/description-translations")
    public ResponseEntity<ApiResponse<ArtistTranslationImportResult>> importArtistTranslationCsv(
            @RequestParam String path
    ) {
        ArtistTranslationImportResult result = artistTranslationCsvImportService.importTranslationCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "아티스트 소개·팬덤 번역 CSV 적재 완료"));
    }

    // 아티스트 인기 지표 적재 (k_artist_popularity.csv, Last.fm 상위 5곡 평균 청취자 수, 아티스트 적재 이후에 호출)
    @PostMapping("/popularity")
    public ResponseEntity<ApiResponse<PopularityImportResult>> importArtistPopularityCsv(
            @RequestParam String path
    ) {
        PopularityImportResult result = artistPopularityCsvImportService.importPopularityCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "아티스트 인기 지표 CSV 적재 완료"));
    }

    // 그룹 멤버 적재 (k_music_member.csv, 아티스트 적재 이후에 호출). 다시 적재하면 CSV 와 똑같아진다
    @PostMapping("/members")
    public ResponseEntity<ApiResponse<MemberImportResult>> importMemberCsv(
            @RequestParam String path
    ) {
        MemberImportResult result = memberCsvImportService.importMemberCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "멤버 CSV 적재 완료"));
    }
}
