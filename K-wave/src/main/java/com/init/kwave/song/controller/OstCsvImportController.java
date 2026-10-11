package com.init.kwave.song.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.song.dto.OstImportResult;
import com.init.kwave.song.service.OstCsvImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Path;

@RestController
@RequestMapping("/api/v1/import/osts")
@RequiredArgsConstructor
public class OstCsvImportController {

    private final OstCsvImportService ostCsvImportService;

    // OST CSV 적재 (곡 저장 + 영상과 OST_OF 관계 연결). OST 아티스트는 먼저 /import/artists/base 로 적재한다
    @PostMapping
    public ResponseEntity<ApiResponse<OstImportResult>> importOstCsv(
            @RequestParam String path
    ) {
        OstImportResult result = ostCsvImportService.importOstCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "OST CSV 적재 완료"));
    }
}
