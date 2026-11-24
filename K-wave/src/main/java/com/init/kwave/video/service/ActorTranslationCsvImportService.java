package com.init.kwave.video.service;

import com.init.kwave.video.dto.ActorTranslationImportResult;
import com.init.kwave.video.entity.Actor;
import com.init.kwave.video.entity.ActorTranslation;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.ActorTranslationRepository;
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

@Slf4j
@Service
@RequiredArgsConstructor
public class ActorTranslationCsvImportService {

    // 한국어(ko) 원문은 actor.name 이 관리하므로 번역 적재로는 넣지 않는다
    private static final Set<String> TRANSLATED_LANGUAGES = Set.of("en", "zh", "ja");
    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_SOURCE_LENGTH = 50;

    private enum Outcome { INSERTED, UPDATED, SKIPPED_LANGUAGE, SKIPPED_EMPTY, SKIPPED_NO_ACTOR }

    private final ActorRepository actorRepository;
    private final ActorTranslationRepository translationRepository;

    // 배우 이름 번역 CSV(tmdb_person_id, name_ko, language, name, source)를 읽어 TMDB 인물 ID 가 같은 배우에 언어별 이름을 넣는다.
    // 이미 있으면 새 값으로 바꾼다
    @Transactional
    public ActorTranslationImportResult importTranslationCsv(Path csvPath) {
        Map<Long, Integer> actorIds = actorRepository.findAll().stream()
                .filter(actor -> actor.getTmdbPersonId() != null)
                .collect(Collectors.toMap(Actor::getTmdbPersonId, Actor::getActorId, (a, b) -> a));
        Map<ActorTranslation.Key, ActorTranslation> existing = translationRepository.findAll().stream()
                .collect(Collectors.toMap(t -> new ActorTranslation.Key(t.getActorId(), t.getLanguage()), Function.identity()));
        Map<Outcome, Integer> counts = new EnumMap<>(Outcome.class);
        int totalProcessed = 0;

        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            skipBom(br);
            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = csvReader.readMap()) != null) {
                    totalProcessed++;
                    counts.merge(importRow(row, actorIds, existing), 1, Integer::sum);
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }

        ActorTranslationImportResult result = new ActorTranslationImportResult(
                totalProcessed,
                counts.getOrDefault(Outcome.INSERTED, 0),
                counts.getOrDefault(Outcome.UPDATED, 0),
                counts.getOrDefault(Outcome.SKIPPED_LANGUAGE, 0),
                counts.getOrDefault(Outcome.SKIPPED_EMPTY, 0),
                counts.getOrDefault(Outcome.SKIPPED_NO_ACTOR, 0));
        log.info("배우 이름 번역 적재 완료: {}", result);
        return result;
    }

    // 한 행을 저장하고 처리 결과를 돌려준다
    private Outcome importRow(Map<String, String> row, Map<Long, Integer> actorIds,
                              Map<ActorTranslation.Key, ActorTranslation> existing) {
        String language = CsvValues.trimToNull(row.get("language"));
        if (language == null || !TRANSLATED_LANGUAGES.contains(language)) {
            return Outcome.SKIPPED_LANGUAGE;
        }
        String name = CsvValues.trimToNull(row.get("name"));
        if (name == null) {
            return Outcome.SKIPPED_EMPTY;
        }
        Integer actorId = actorId(row.get("tmdb_person_id"), actorIds);
        if (actorId == null) {
            return Outcome.SKIPPED_NO_ACTOR;
        }
        String trimmedName = truncate(name, MAX_NAME_LENGTH);
        String source = truncate(CsvValues.trimToNull(row.get("source")), MAX_SOURCE_LENGTH);
        ActorTranslation.Key key = new ActorTranslation.Key(actorId, language);
        ActorTranslation translation = existing.get(key);
        if (translation != null) {
            translation.update(trimmedName, source);
            return Outcome.UPDATED;
        }
        ActorTranslation created = translationRepository.save(new ActorTranslation(actorId, language, trimmedName, source));
        existing.put(key, created);
        return Outcome.INSERTED;
    }

    // TMDB 인물 ID 로 배우 ID 를 찾는다. 숫자가 아니거나 배우가 없으면 null
    private static Integer actorId(String rawPersonId, Map<Long, Integer> actorIds) {
        String trimmed = CsvValues.trimToNull(rawPersonId);
        if (trimmed == null || !trimmed.chars().allMatch(Character::isDigit)) {
            return null;
        }
        return actorIds.get(Long.valueOf(trimmed));
    }

    private static String truncate(String value, int maxLength) {
        return value == null || value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    // UTF-8 BOM 이 맨 앞에 있으면 건너뛴다
    private static void skipBom(BufferedReader br) throws IOException {
        br.mark(1);
        if (br.read() != 0xFEFF) {
            br.reset();
        }
    }
}
