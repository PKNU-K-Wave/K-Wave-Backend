package com.init.kwave.video.service;

import com.init.kwave.video.dto.NameTranslationImportResult;
import com.init.kwave.video.entity.CharacterNameTranslation;
import com.init.kwave.video.entity.DirectorTranslation;
import com.init.kwave.video.repository.CharacterNameTranslationRepository;
import com.init.kwave.video.repository.DirectorTranslationRepository;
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
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

// 감독 이름 번역·배역 이름 영문 표기 CSV 를 적재한다 (#116). 이미 있으면 새 값으로 바꿔 여러 번 실행해도 안전하다
@Slf4j
@Service
@RequiredArgsConstructor
public class CrewNameTranslationCsvImportService {

    private static final Set<String> TRANSLATED_LANGUAGES = Set.of("en", "zh", "ja");
    private static final int MAX_DIRECTOR_NAME_LENGTH = 100;
    private static final int MAX_CHARACTER_NAME_LENGTH = 255;
    private static final int MAX_SOURCE_LENGTH = 50;
    private static final int MAX_METHOD_LENGTH = 10;

    private enum Outcome { INSERTED, UPDATED, SKIPPED_LANGUAGE, SKIPPED_EMPTY, SKIPPED_INVALID }

    private final DirectorTranslationRepository directorTranslationRepository;
    private final CharacterNameTranslationRepository characterNameTranslationRepository;

    // 감독 이름 번역 CSV(tmdb_person_id, name_ko, language, name, source). 감독은 video.director_tmdb_id 로 이어진다
    @Transactional
    public NameTranslationImportResult importDirectorCsv(Path csvPath) {
        Map<DirectorTranslation.Key, DirectorTranslation> existing = directorTranslationRepository.findAll().stream()
                .collect(Collectors.toMap(t -> new DirectorTranslation.Key(t.getTmdbPersonId(), t.getLanguage()),
                        Function.identity()));
        NameTranslationImportResult result = read(csvPath, row -> importDirectorRow(row, existing));
        log.info("감독 이름 번역 적재 완료: {}", result);
        return result;
    }

    // 배역 이름 영문 표기 CSV(name_ko, name_en, method). 원문은 공백을 한 칸으로 정리한 값으로 저장한다
    @Transactional
    public NameTranslationImportResult importCharacterCsv(Path csvPath) {
        Map<String, CharacterNameTranslation> existing = characterNameTranslationRepository.findAll().stream()
                .collect(Collectors.toMap(CharacterNameTranslation::getNameKo, Function.identity()));
        NameTranslationImportResult result = read(csvPath, row -> importCharacterRow(row, existing));
        log.info("배역 이름 영문 표기 적재 완료: {}", result);
        return result;
    }

    private Outcome importDirectorRow(Map<String, String> row, Map<DirectorTranslation.Key, DirectorTranslation> existing) {
        String language = CsvValues.trimToNull(row.get("language"));
        if (language == null || !TRANSLATED_LANGUAGES.contains(language)) {
            return Outcome.SKIPPED_LANGUAGE;
        }
        String name = truncate(CsvValues.trimToNull(row.get("name")), MAX_DIRECTOR_NAME_LENGTH);
        if (name == null) {
            return Outcome.SKIPPED_EMPTY;
        }
        String rawId = CsvValues.trimToNull(row.get("tmdb_person_id"));
        if (rawId == null || !rawId.chars().allMatch(Character::isDigit)) {
            return Outcome.SKIPPED_INVALID;
        }
        String source = truncate(CsvValues.trimToNull(row.get("source")), MAX_SOURCE_LENGTH);
        DirectorTranslation.Key key = new DirectorTranslation.Key(Long.valueOf(rawId), language);
        DirectorTranslation translation = existing.get(key);
        if (translation != null) {
            translation.update(name, source);
            return Outcome.UPDATED;
        }
        existing.put(key, directorTranslationRepository.save(new DirectorTranslation(Long.valueOf(rawId), language, name, source)));
        return Outcome.INSERTED;
    }

    private Outcome importCharacterRow(Map<String, String> row, Map<String, CharacterNameTranslation> existing) {
        String nameKo = CharacterNameLoader.key(row.get("name_ko"));
        String nameEn = truncate(CsvValues.trimToNull(row.get("name_en")), MAX_CHARACTER_NAME_LENGTH);
        if (nameKo.isEmpty() || nameEn == null) {
            return Outcome.SKIPPED_EMPTY;
        }
        if (nameKo.length() > MAX_CHARACTER_NAME_LENGTH) {
            return Outcome.SKIPPED_INVALID;
        }
        String method = truncate(CsvValues.trimToNull(row.get("method")), MAX_METHOD_LENGTH);
        CharacterNameTranslation translation = existing.get(nameKo);
        if (translation != null) {
            translation.update(nameEn, method);
            return Outcome.UPDATED;
        }
        existing.put(nameKo, characterNameTranslationRepository.save(new CharacterNameTranslation(nameKo, nameEn, method)));
        return Outcome.INSERTED;
    }

    // CSV 를 한 줄씩 읽어 행마다 importRow 를 부르고 결과를 센다
    private static NameTranslationImportResult read(Path csvPath, Function<Map<String, String>, Outcome> importRow) {
        Map<Outcome, Integer> counts = new EnumMap<>(Outcome.class);
        int totalProcessed = 0;
        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            skipBom(br);
            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = csvReader.readMap()) != null) {
                    totalProcessed++;
                    counts.merge(importRow.apply(row), 1, Integer::sum);
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }
        return new NameTranslationImportResult(
                totalProcessed,
                counts.getOrDefault(Outcome.INSERTED, 0),
                counts.getOrDefault(Outcome.UPDATED, 0),
                counts.getOrDefault(Outcome.SKIPPED_LANGUAGE, 0),
                counts.getOrDefault(Outcome.SKIPPED_EMPTY, 0),
                counts.getOrDefault(Outcome.SKIPPED_INVALID, 0));
    }

    private static String truncate(String value, int maxLength) {
        return value == null || value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private static void skipBom(BufferedReader br) throws IOException {
        br.mark(1);
        if (br.read() != 0xFEFF) {
            br.reset();
        }
    }
}
