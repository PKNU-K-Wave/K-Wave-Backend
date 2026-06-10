package com.init.kwave.artist.service;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.SubcategoryRepository;
import com.opencsv.CSVReaderHeaderAware;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class ArtistCsvImportService {

    private final ArtistRepository artistRepository;
    private final ContentRepository contentRepository;
    private final SubcategoryRepository subcategoryRepository;

    @Transactional
    public void importArtistCsv(Path csvPath) {

        try (BufferedReader br =
                     Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {

            // CSV 파일 저장 시 들어간 UTF-8 BOM(Byte Order Mark) 제거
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

                log.info("headers = {}", row.keySet());

                String externalArtistId = row.get("artist_id");
                String artistName = row.get("artist_name");

                log.info("artist_id = {}", externalArtistId);

                if (artistRepository.existsByExternalArtistId(externalArtistId)) {
                    throw new IllegalStateException(
                            "Already exists: " + externalArtistId
                    );
                }

                Content content = contentRepository.save(
                        Content.builder()
                                .subcategory(
                                        subcategoryRepository.findByCode("ARTIST")
                                                .orElseThrow(() ->
                                                        new IllegalArgumentException(
                                                                "ARTIST subcategory not found"))
                                )
                                .build()
                );

                Artist artist = Artist.builder()
                        .externalArtistId(externalArtistId)
                        .content(content)
                        .name(artistName)
                        .fandomName(row.get("fandom_name"))
                        .instagramUrl(row.get("instagram_official"))
                        .repImgUrl(row.get("profile_image"))
                        .isGroup("그룹".equals(row.get("group_or_solo")))
                        .build();

                artistRepository.save(artist);
            }

        } catch (Exception e) {
            throw new RuntimeException("Artist CSV import failed", e);
        }
    }
}