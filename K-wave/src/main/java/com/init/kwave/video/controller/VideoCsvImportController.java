package com.init.kwave.video.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.video.dto.BackgroundImportResult;
import com.init.kwave.video.dto.CastOrderFillResult;
import com.init.kwave.video.dto.TranslationImportResult;
import com.init.kwave.video.dto.VideoBulkImportResult;
import com.init.kwave.video.dto.VideoCsvImportResult;
import com.init.kwave.video.service.VideoBackgroundCsvImportService;
import com.init.kwave.video.service.VideoBackgroundTranslationCsvImportService;
import com.init.kwave.video.service.VideoCastOrderFillService;
import com.init.kwave.video.service.VideoCsvImportService;
import com.init.kwave.video.service.VideoTranslationCsvImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Path;

@RestController
@RequestMapping("/api/v1/import/videos")
@RequiredArgsConstructor
public class VideoCsvImportController {

    private final VideoCsvImportService videoCsvImportService;
    private final VideoBackgroundCsvImportService videoBackgroundCsvImportService;
    private final VideoCastOrderFillService videoCastOrderFillService;
    private final VideoTranslationCsvImportService videoTranslationCsvImportService;
    private final VideoBackgroundTranslationCsvImportService videoBackgroundTranslationCsvImportService;

    // 이미 적재된 출연 행에 출연 순서(배우1~배우5)를 채운다 (DB 를 비우지 않는 보정, 여러 번 실행해도 안전)
    @PostMapping("/cast-order")
    public ResponseEntity<ApiResponse<CastOrderFillResult>> fillCastOrder(
            @RequestParam String path
    ) {
        CastOrderFillResult result = videoCastOrderFillService.fillCastOrder(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "출연 순서 보정 완료"));
    }

    // 문화 배경 CSV 적재 (영상별 한국어 배경 설명)
    @PostMapping("/background")
    public ResponseEntity<ApiResponse<BackgroundImportResult>> importBackgroundCsv(
            @RequestParam String path
    ) {
        BackgroundImportResult result = videoBackgroundCsvImportService.importBackgroundCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "문화 배경 CSV 적재 완료"));
    }

    // 문화 배경 번역 CSV 적재 (기계번역한 en/zh/ja 배경 설명, 다시 실행하면 새 값으로 바꿈)
    @PostMapping("/background-translations")
    public ResponseEntity<ApiResponse<TranslationImportResult>> importBackgroundTranslationCsv(
            @RequestParam String path
    ) {
        TranslationImportResult result = videoBackgroundTranslationCsvImportService.importBackgroundTranslationCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "문화 배경 번역 CSV 적재 완료"));
    }

    // 작품 번역 CSV 적재 (TMDB 에서 받은 en/zh/ja 제목·줄거리, 다시 실행하면 새 값으로 바꿈)
    @PostMapping("/translations")
    public ResponseEntity<ApiResponse<TranslationImportResult>> importTranslationCsv(
            @RequestParam String path
    ) {
        TranslationImportResult result = videoTranslationCsvImportService.importTranslationCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "작품 번역 CSV 적재 완료"));
    }

    // CSV 전체 적재 (video 2000행 + actor + video_actor)
    @PostMapping("/base")
    public ResponseEntity<ApiResponse<VideoBulkImportResult>> importAllBaseCsv(
            @RequestParam String path
    ) {
        VideoBulkImportResult result = videoCsvImportService.importAllBaseCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "Video CSV 전체 적재 완료"));
    }

    @PostMapping("/base/first")
    public ResponseEntity<ApiResponse<VideoCsvImportResult>> importFirstBaseCsv(
            @RequestParam String path
    ) {
        System.out.println("API 호출됨");
        System.out.println("PATH = " + path);

        VideoCsvImportResult result = videoCsvImportService.importFirstBaseCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "Imported first video base CSV row"));
    }
}
