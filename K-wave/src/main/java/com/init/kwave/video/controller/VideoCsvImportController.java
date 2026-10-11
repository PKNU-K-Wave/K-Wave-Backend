package com.init.kwave.video.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.video.dto.BackgroundImportResult;
import com.init.kwave.video.dto.VideoBulkImportResult;
import com.init.kwave.video.dto.VideoCsvImportResult;
import com.init.kwave.video.service.VideoBackgroundCsvImportService;
import com.init.kwave.video.service.VideoCsvImportService;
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

    // 문화 배경 CSV 적재 (영상별 한국어 배경 설명)
    @PostMapping("/background")
    public ResponseEntity<ApiResponse<BackgroundImportResult>> importBackgroundCsv(
            @RequestParam String path
    ) {
        BackgroundImportResult result = videoBackgroundCsvImportService.importBackgroundCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "문화 배경 CSV 적재 완료"));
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
