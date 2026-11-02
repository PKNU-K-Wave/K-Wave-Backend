package com.init.kwave.artist.service;

import com.init.kwave.artist.dto.ArtistTranslationImportResult;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.entity.ArtistTranslation;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.artist.repository.ArtistTranslationRepository;
import com.opencsv.CSVReaderHeaderAware;
import com.opencsv.exceptions.CsvValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ArtistTranslationCsvImportService {

    // 한국어(ko) 원문은 아티스트 CSV 가 관리하므로 번역 적재로는 덮어쓰지 않는다
    private static final Set<String> TRANSLATED_LANGUAGES = Set.of("en", "zh", "ja");

    private enum Outcome { INSERTED, UPDATED, SKIPPED_LANGUAGE, SKIPPED_EMPTY, SKIPPED_NO_ARTIST }

    private final ArtistRepository artistRepository;
    private final ArtistTranslationRepository artistTranslationRepository;

    // 아티스트 번역 CSV(artist_id, language, description, fandom_name, fandom_culture)를 읽어
    // en/zh/ja 소개·팬덤 번역을 넣거나 새 값으로 바꾼다
    @Transactional
    public ArtistTranslationImportResult importTranslationCsv(Path csvPath) {
        Map<String, Integer> artistIds = artistRepository.findAll().stream()
                .collect(Collectors.toMap(Artist::getExternalArtistId, Artist::getArtistId));
        Map<Outcome, Integer> counts = new EnumMap<>(Outcome.class);
        int totalProcessed = 0;

        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            skipBom(br);
            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = csvReader.readMap()) != null) {
                    totalProcessed++;
                    counts.merge(importRow(row, artistIds), 1, Integer::sum);
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }

        ArtistTranslationImportResult result = toResult(totalProcessed, counts);
        log.info("아티스트 소개·팬덤 번역 적재 완료: {}", result);
        return result;
    }

    // 한 행을 저장하고 처리 결과를 돌려준다
    private Outcome importRow(Map<String, String> row, Map<String, Integer> artistIds) {
        String language = trimToNull(row.get("language"));
        if (language == null || !TRANSLATED_LANGUAGES.contains(language)) {
            return Outcome.SKIPPED_LANGUAGE;
        }
        String description = trimToNull(row.get("description"));
        String fandomName = trimToNull(row.get("fandom_name"));
        String fandomCulture = trimToNull(row.get("fandom_culture"));
        if (description == null && fandomName == null && fandomCulture == null) {
            return Outcome.SKIPPED_EMPTY;
        }
        Integer artistId = artistIds.get(trimToNull(row.get("artist_id")));
        if (artistId == null) {
            return Outcome.SKIPPED_NO_ARTIST;
        }
        return saveTranslation(artistId, language, description, fandomName, fandomCulture);
    }

    // 같은 언어 번역이 있으면 새 값으로 바꾸고, 없으면 새로 넣는다
    private Outcome saveTranslation(Integer artistId, String language, String description,
                                    String fandomName, String fandomCulture) {
        Optional<ArtistTranslation> existing = artistTranslationRepository.findByArtistIdAndLanguage(artistId, language);
        if (existing.isPresent()) {
            existing.get().changeText(description, fandomName, fandomCulture);
            return Outcome.UPDATED;
        }
        artistTranslationRepository.save(ArtistTranslation.builder()
                .artistId(artistId)
                .language(language)
                .description(description)
                .fandomName(fandomName)
                .fandomCulture(fandomCulture)
                .build());
        return Outcome.INSERTED;
    }

    private ArtistTranslationImportResult toResult(int totalProcessed, Map<Outcome, Integer> counts) {
        return new ArtistTranslationImportResult(
                totalProcessed,
                counts.getOrDefault(Outcome.INSERTED, 0),
                counts.getOrDefault(Outcome.UPDATED, 0),
                counts.getOrDefault(Outcome.SKIPPED_LANGUAGE, 0),
                counts.getOrDefault(Outcome.SKIPPED_EMPTY, 0),
                counts.getOrDefault(Outcome.SKIPPED_NO_ARTIST, 0));
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    // UTF-8 BOM 이 맨 앞에 있으면 건너뛴다
    private static void skipBom(BufferedReader br) throws IOException {
        br.mark(1);
        if (br.read() != 0xFEFF) {
            br.reset();
        }
    }
}
