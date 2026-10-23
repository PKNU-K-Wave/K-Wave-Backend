package com.init.kwave.artist.service;

import com.init.kwave.artist.dto.ArtistBulkImportResult;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.entity.Member;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.artist.repository.MemberRepository;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.SubcategoryRepository;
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
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class ArtistCsvImportService {

    private final ArtistRepository artistRepository;
    private final MemberRepository memberRepository;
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

    // CSV 전체 행을 적재한다 (artist + member)
    @Transactional
    public ArtistBulkImportResult importAllArtistCsv(Path csvPath) {
        int totalProcessed = 0;
        int imported = 0;
        int skipped = 0;
        int membersCreated = 0;

        Subcategory subcategory = subcategoryRepository.findByCode("ARTIST")
                .orElseThrow(() -> new EntityNotFoundException("ARTIST subcategory not found"));

        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            skipBom(br);

            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = csvReader.readMap()) != null) {
                    totalProcessed++;

                    String externalArtistId = emptyToNull(row.get("artist_id"));
                    if (externalArtistId == null) {
                        skipped++;
                        continue;
                    }

                    if (artistRepository.existsByExternalArtistId(externalArtistId)) {
                        skipped++;
                        continue;
                    }

                    Content content = contentRepository.save(
                            Content.builder()
                                    .subcategory(subcategory)
                                    .build()
                    );

                    Artist artist = artistRepository.save(Artist.builder()
                            .externalArtistId(externalArtistId)
                            .content(content)
                            .name(row.get("artist_name"))
                            .fandomName(emptyToNull(row.get("fandom_name")))
                            .instagramUrl(emptyToNull(row.get("instagram_official")))
                            .repImgUrl(emptyToNull(row.get("profile_image")))
                            .isGroup("그룹".equals(row.get("group_or_solo")))
                            .itunesId(emptyToNull(row.get("itunes_id")))
                            .generation(emptyToNull(row.get("generation")))
                            .debutYear(parseInteger(emptyToNull(row.get("debut_year"))))
                            .agency(emptyToNull(row.get("agency")))
                            .genres(emptyToNull(row.get("genres")))
                            .description(emptyToNull(row.get("description")))
                            .fandomCulture(emptyToNull(row.get("fandom_culture")))
                            .trackTotal(parseInteger(emptyToNull(row.get("track_total"))))
                            .build());

                    String rawMembers = emptyToNull(row.get("members"));
                    if (rawMembers != null) {
                        for (String name : rawMembers.split(",")) {
                            String cleanName = name.trim();
                            if (cleanName.isEmpty()) continue;

                            memberRepository.save(Member.builder()
                                    .artist(artist)
                                    .name(cleanName)
                                    .build());
                            membersCreated++;
                        }
                    }

                    imported++;
                    if (imported % 50 == 0) {
                        log.info("Artist 적재 진행: {}/{}", imported, totalProcessed);
                    }
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }

        log.info("Artist 적재 완료: 총 {}행, 성공 {}, 스킵 {}, 멤버 신규 {}",
                totalProcessed, imported, skipped, membersCreated);

        return new ArtistBulkImportResult(totalProcessed, imported, skipped, membersCreated);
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
}