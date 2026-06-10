package com.init.kwave.artist.controller;

import com.init.kwave.artist.service.ArtistCsvImportService;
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

    @PostMapping
    public ResponseEntity<String> importArtist(
            @RequestParam String path
    ) {
        artistCsvImportService.importArtistCsv(Path.of(path));
        return ResponseEntity.ok("Artist CSV imported");
    }
}
