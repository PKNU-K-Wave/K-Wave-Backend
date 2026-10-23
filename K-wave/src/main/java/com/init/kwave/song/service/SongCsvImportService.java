package com.init.kwave.song.service;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.SubcategoryRepository;
import com.init.kwave.song.dto.SongBulkImportResult;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import com.opencsv.CSVReaderHeaderAware;
import com.opencsv.exceptions.CsvValidationException;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class SongCsvImportService {

    private final SongRepository songRepository;
    private final ArtistRepository artistRepository;
    private final ContentRepository contentRepository;
    private final SubcategoryRepository subcategoryRepository;

    @Transactional
    public void importSongCsv(Path csvPath) {

        try (BufferedReader br =
                     Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {

            br.mark(1);

            int firstChar = br.read();

            if (firstChar != 0xFEFF) {
                br.reset();
            }

            try (CSVReaderHeaderAware reader =
                         new CSVReaderHeaderAware(br)) {

                Map<String, String> row = reader.readMap();

                if (row == null) {
                    throw new IllegalArgumentException("CSV has no data");
                }

                String externalArtistId = row.get("artist_id");

                Artist artist = artistRepository
                        .findByExternalArtistId(externalArtistId)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Artist not found: " + externalArtistId
                                ));

                Subcategory subcategory = subcategoryRepository
                        .findByCode("SONG")
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "SONG subcategory not found"
                                ));

                Content content = contentRepository.save(
                        Content.builder()
                                .subcategory(subcategory)
                                .build()
                );

                Song song = Song.builder()
                        .content(content)
                        .artist(artist)
                        .title(row.get("title"))
                        .albumImgUrl(row.get("album_image"))
                        .releaseDate(parseDate(row.get("release_date")))
                        .externalMusicId(row.get("music_id"))
                        .build();

                songRepository.save(song);
            }

        } catch (Exception e) {
            throw new RuntimeException("Song CSV import failed", e);
        }
    }

    private LocalDate parseDate(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return LocalDate.parse(value.trim());
    }

    // CSV 전체 행을 적재한다 (song)
    @Transactional
    public SongBulkImportResult importAllSongCsv(Path csvPath) {
        int totalProcessed = 0;
        int imported = 0;
        int skippedDuplicate = 0;
        int skippedMissingArtist = 0;

        Subcategory subcategory = subcategoryRepository.findByCode("SONG")
                .orElseThrow(() -> new EntityNotFoundException("SONG subcategory not found"));

        Map<String, Artist> artistCache = new HashMap<>();
        artistRepository.findAll().forEach(a -> artistCache.put(a.getExternalArtistId(), a));

        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            skipBom(br);

            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = csvReader.readMap()) != null) {
                    totalProcessed++;

                    String externalMusicId = emptyToNull(row.get("music_id"));
                    if (externalMusicId == null || songRepository.existsByExternalMusicId(externalMusicId)) {
                        skippedDuplicate++;
                        continue;
                    }

                    String externalArtistId = row.get("artist_id");
                    Artist artist = artistCache.get(externalArtistId);
                    if (artist == null) {
                        skippedMissingArtist++;
                        log.warn("Artist not found for song {}: artist_id={}", externalMusicId, externalArtistId);
                        continue;
                    }

                    Content content = contentRepository.save(
                            Content.builder()
                                    .subcategory(subcategory)
                                    .build()
                    );

                    Song song = Song.builder()
                            .content(content)
                            .artist(artist)
                            .title(row.get("title"))
                            .albumImgUrl(emptyToNull(row.get("album_image")))
                            .releaseDate(parseDate(row.get("release_date")))
                            .externalMusicId(externalMusicId)
                            .itunesTrackId(emptyToNull(row.get("itunes_track_id")))
                            .genre(emptyToNull(row.get("genre")))
                            .trackSeconds(parseTrackSeconds(row.get("track_time")))
                            .recordType(emptyToNull(row.get("record_type")))
                            .trackPosition(parseInteger(emptyToNull(row.get("track_position"))))
                            .trackCount(parseInteger(emptyToNull(row.get("track_count"))))
                            .isTitleTrack("Y".equals(row.get("is_title")))
                            .previewUrl(emptyToNull(row.get("preview_url")))
                            .build();

                    songRepository.save(song);

                    imported++;
                    if (imported % 50 == 0) {
                        log.info("Song 적재 진행: {}/{}", imported, totalProcessed);
                    }
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }

        log.info("Song 적재 완료: 총 {}행, 성공 {}, 중복 스킵 {}, 아티스트 없음 스킵 {}",
                totalProcessed, imported, skippedDuplicate, skippedMissingArtist);

        return new SongBulkImportResult(totalProcessed, imported, skippedDuplicate, skippedMissingArtist);
    }

    private static void skipBom(BufferedReader br) throws IOException {
        br.mark(1);
        int firstChar = br.read();
        if (firstChar != 0xFEFF) {
            br.reset();
        }
    }

    private static String emptyToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static Integer parseInteger(String value) {
        if (value == null) return null;
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // CSV track_time("3:37")을 초 단위로 변환한다. 형식이 다르면 null
    private static Integer parseTrackSeconds(String value) {
        String trimmed = emptyToNull(value);
        if (trimmed == null) return null;
        String[] parts = trimmed.split(":");
        if (parts.length != 2) return null;
        try {
            int minutes = Integer.parseInt(parts[0].trim());
            int seconds = Integer.parseInt(parts[1].trim());
            return minutes * 60 + seconds;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}