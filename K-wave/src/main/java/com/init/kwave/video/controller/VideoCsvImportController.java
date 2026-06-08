package com.init.kwave.video.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.video.dto.VideoCsvImportResult;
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
