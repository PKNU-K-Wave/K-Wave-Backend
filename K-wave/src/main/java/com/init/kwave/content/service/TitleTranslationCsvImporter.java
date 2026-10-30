package com.init.kwave.content.service;

import com.init.kwave.content.dto.TitleTranslationImportResult;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.opencsv.CSVReaderHeaderAware;
import com.opencsv.exceptions.CsvValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 제목·이름만 있는 번역 CSV(대상 ID, language, 제목)를 content_translation 에 넣거나 새 값으로 바꾼다.
// 곡 제목과 아티스트 이름이 같이 쓴다. 대상 ID → content_id 변환은 호출하는 쪽이 넘긴다
@Component
@RequiredArgsConstructor
public class TitleTranslationCsvImporter {

    // 한국어(ko) 원문은 기본 CSV 가 관리하므로 번역 적재로는 덮어쓰지 않는다
    private static final Set<String> TRANSLATED_LANGUAGES = Set.of("en", "zh", "ja");

    private enum Outcome { INSERTED, UPDATED, SKIPPED_LANGUAGE, SKIPPED_EMPTY, SKIPPED_NO_TARGET }

    private record Row(Integer contentId, String language, String title) {
    }

    private final ContentTranslationRepository contentTranslationRepository;

    // idColumn·titleColumn 이름으로 CSV 를 읽는다. contentIds 에 없는 대상은 건너뛴다.
    // 이미 있는 번역은 제목만 바꾸고 설명은 그대로 둔다
    public TitleTranslationImportResult importCsv(
            Path csvPath, String idColumn, String titleColumn, Map<String, Integer> contentIds) {
        Map<Outcome, Integer> counts = new EnumMap<>(Outcome.class);
        List<Row> rows = new ArrayList<>();
        int totalProcessed = 0;

        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            skipBom(br);
            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> line;
                while ((line = csvReader.readMap()) != null) {
                    totalProcessed++;
                    Outcome skipped = validate(line, idColumn, titleColumn, contentIds);
                    if (skipped != null) {
                        counts.merge(skipped, 1, Integer::sum);
                        continue;
                    }
                    rows.add(new Row(contentIds.get(trimToNull(line.get(idColumn))),
                            trimToNull(line.get("language")), trimToNull(line.get(titleColumn))));
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }

        Map<String, Map<Integer, ContentTranslation>> existing = loadExisting(rows);
        for (Row row : rows) {
            counts.merge(save(row, existing.get(row.language())), 1, Integer::sum);
        }
        return toResult(totalProcessed, counts);
    }

    // 건너뛸 행이면 그 사유, 저장할 행이면 null
    private Outcome validate(Map<String, String> line, String idColumn, String titleColumn, Map<String, Integer> contentIds) {
        String language = trimToNull(line.get("language"));
        if (language == null || !TRANSLATED_LANGUAGES.contains(language)) {
            return Outcome.SKIPPED_LANGUAGE;
        }
        if (trimToNull(line.get(titleColumn)) == null) {
            return Outcome.SKIPPED_EMPTY;
        }
        String id = trimToNull(line.get(idColumn));
        if (id == null || !contentIds.containsKey(id)) {
            return Outcome.SKIPPED_NO_TARGET;
        }
        return null;
    }

    // 언어마다 이미 있는 번역을 한 번에 불러온다 (행마다 조회하지 않으려고)
    private Map<String, Map<Integer, ContentTranslation>> loadExisting(List<Row> rows) {
        Map<String, List<Integer>> idsByLanguage = new HashMap<>();
        rows.forEach(r -> idsByLanguage.computeIfAbsent(r.language(), k -> new ArrayList<>()).add(r.contentId()));

        Map<String, Map<Integer, ContentTranslation>> existing = new HashMap<>();
        idsByLanguage.forEach((language, ids) -> {
            Map<Integer, ContentTranslation> byContentId = new HashMap<>();
            contentTranslationRepository.findByContentIdInAndLanguage(ids, language)
                    .forEach(t -> byContentId.put(t.getContentId(), t));
            existing.put(language, byContentId);
        });
        return existing;
    }

    // 같은 언어 번역이 있으면 제목만 바꾸고, 없으면 새로 넣는다
    private Outcome save(Row row, Map<Integer, ContentTranslation> existing) {
        ContentTranslation translation = existing.get(row.contentId());
        if (translation != null) {
            translation.changeText(row.title(), translation.getDescription());
            return Outcome.UPDATED;
        }
        ContentTranslation created = contentTranslationRepository.save(ContentTranslation.builder()
                .contentId(row.contentId())
                .language(row.language())
                .title(row.title())
                .build());
        // 같은 CSV 에 같은 대상·언어가 또 나오면 새로 넣지 않고 갱신하게 둔다
        existing.put(row.contentId(), created);
        return Outcome.INSERTED;
    }

    private TitleTranslationImportResult toResult(int totalProcessed, Map<Outcome, Integer> counts) {
        return new TitleTranslationImportResult(
                totalProcessed,
                counts.getOrDefault(Outcome.INSERTED, 0),
                counts.getOrDefault(Outcome.UPDATED, 0),
                counts.getOrDefault(Outcome.SKIPPED_LANGUAGE, 0),
                counts.getOrDefault(Outcome.SKIPPED_EMPTY, 0),
                counts.getOrDefault(Outcome.SKIPPED_NO_TARGET, 0));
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
