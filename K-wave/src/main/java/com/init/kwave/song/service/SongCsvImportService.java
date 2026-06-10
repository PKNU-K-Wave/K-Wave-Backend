package com.init.kwave.song.service;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.SubcategoryRepository;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import com.opencsv.CSVReaderHeaderAware;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;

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
}