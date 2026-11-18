package com.init.kwave.trend.service;

import com.init.kwave.trend.dto.TrendItemImportResult;
import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemCategory;
import com.init.kwave.trend.entity.TrendItemTranslation;
import com.init.kwave.trend.repository.TrendItemRepository;
import com.init.kwave.trend.repository.TrendItemTranslationRepository;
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
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

// 유행 아이템 CSV 적재. 다시 적재하면 CSV 값으로 덮어쓴다 (배지·상태·검색 추이는 건드리지 않는다)
@Slf4j
@Service
@RequiredArgsConstructor
public class TrendItemCsvImportService {

    // 한국어는 k_trend_item.csv 본문이 원문이라 번역 CSV 는 en/ja/zh 만 받는다
    private static final Set<String> TRANSLATION_LANGUAGES = Set.of("en", "ja", "zh");
    // 데이터랩 검색어 그룹 하나에 넣을 수 있는 최대 개수
    private static final int MAX_KEYWORDS = 20;

    private final TrendItemRepository itemRepository;
    private final TrendItemTranslationRepository translationRepository;

    /** k_trend_item.csv: item_id, name, name_romanized, category, search_keywords, description, example,
     *  example_romanized, reference_url, image_url, image_author, image_license, image_source_url, started_on **/
    @Transactional
    public TrendItemImportResult importItems(Path csvPath) {
        int inserted = 0, updated = 0;
        List<String> skipped = new ArrayList<>();
        for (Map<String, String> row : read(csvPath)) {
            String itemId = text(row, "item_id");
            Optional<String> invalid = validateItem(row);
            if (itemId == null || invalid.isPresent()) {
                skipped.add((itemId == null ? "(item_id 없음)" : itemId) + ": " + invalid.orElse("item_id 없음"));
                continue;
            }
            TrendItemCategory category = TrendItemCategory.valueOf(text(row, "category").toUpperCase(Locale.ROOT));
            LocalDate startedOn = LocalDate.parse(text(row, "started_on"));
            Optional<TrendItem> existing = itemRepository.findByExternalItemId(itemId);
            if (existing.isPresent()) {
                existing.get().update(text(row, "name"), text(row, "name_romanized"), category,
                        text(row, "search_keywords"), text(row, "description"), text(row, "example"),
                        text(row, "example_romanized"), text(row, "reference_url"), text(row, "image_url"),
                        text(row, "image_author"), text(row, "image_license"), text(row, "image_source_url"), startedOn);
                updated++;
            } else {
                itemRepository.save(TrendItem.builder().externalItemId(itemId).name(text(row, "name"))
                        .nameRomanized(text(row, "name_romanized")).category(category)
                        .searchKeywords(text(row, "search_keywords")).description(text(row, "description"))
                        .example(text(row, "example")).exampleRomanized(text(row, "example_romanized"))
                        .referenceUrl(text(row, "reference_url")).imageUrl(text(row, "image_url"))
                        .imageAuthor(text(row, "image_author")).imageLicense(text(row, "image_license"))
                        .imageSourceUrl(text(row, "image_source_url")).startedOn(startedOn).build());
                inserted++;
            }
        }
        TrendItemImportResult result = new TrendItemImportResult(inserted + updated + skipped.size(), inserted, updated, skipped);
        log.info("유행 아이템 적재 완료: {}", result);
        return result;
    }

    /** k_trend_item_translation.csv: item_id, language(en/ja/zh), name, description, example_meaning [, machine_translated(Y/N)] **/
    @Transactional
    public TrendItemImportResult importTranslations(Path csvPath) {
        int inserted = 0, updated = 0;
        List<String> skipped = new ArrayList<>();
        for (Map<String, String> row : read(csvPath)) {
            String itemId = text(row, "item_id");
            String language = Optional.ofNullable(text(row, "language")).map(l -> l.toLowerCase(Locale.ROOT)).orElse(null);
            String name = text(row, "name");
            String key = itemId + "/" + language;
            if (language == null || !TRANSLATION_LANGUAGES.contains(language)) {
                skipped.add(key + ": language 는 en, ja, zh 중 하나");
                continue;
            }
            if (name == null) {
                skipped.add(key + ": name 없음");
                continue;
            }
            Optional<TrendItem> item = itemId == null ? Optional.empty() : itemRepository.findByExternalItemId(itemId);
            if (item.isEmpty()) {
                skipped.add(key + ": 아이템 없음 (k_trend_item.csv 먼저 적재)");
                continue;
            }
            Integer trendItemId = item.get().getTrendItemId();
            Optional<TrendItemTranslation> existing =
                    translationRepository.findById(new TrendItemTranslation.Key(trendItemId, language));
            // machine_translated 열은 내보내기 CSV 에만 있다. 없으면 사람이 검수한 번역으로 본다
            boolean machine = "Y".equalsIgnoreCase(text(row, "machine_translated"));
            if (existing.isPresent()) {
                existing.get().update(name, text(row, "description"), text(row, "example_meaning"));
                existing.get().markMachineTranslated(machine);
                updated++;
            } else {
                TrendItemTranslation translation = new TrendItemTranslation(trendItemId, language, name,
                        text(row, "description"), text(row, "example_meaning"));
                translation.markMachineTranslated(machine);
                translationRepository.save(translation);
                inserted++;
            }
        }
        TrendItemImportResult result = new TrendItemImportResult(inserted + updated + skipped.size(), inserted, updated, skipped);
        log.info("유행 아이템 번역 적재 완료: {}", result);
        return result;
    }

    // 필수값·형식 확인. 문제가 있으면 이유
    private static Optional<String> validateItem(Map<String, String> row) {
        for (String column : List.of("name", "category", "search_keywords", "started_on")) {
            if (text(row, column) == null) {
                return Optional.of(column + " 없음");
            }
        }
        try {
            TrendItemCategory.valueOf(text(row, "category").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Optional.of("category 는 FOOD, ITEM, PERSON, MEME, PLACE 중 하나: " + text(row, "category"));
        }
        try {
            LocalDate.parse(text(row, "started_on"));
        } catch (DateTimeParseException e) {
            return Optional.of("started_on 형식은 yyyy-MM-dd: " + text(row, "started_on"));
        }
        long keywords = java.util.Arrays.stream(text(row, "search_keywords").split("\\|"))
                .filter(k -> !k.isBlank()).count();
        if (keywords > MAX_KEYWORDS) {
            return Optional.of("search_keywords 는 " + MAX_KEYWORDS + "개까지");
        }
        return Optional.empty();
    }

    // 머리글 기준으로 모든 행을 읽는다 (UTF-8 BOM 은 건너뛴다)
    private static List<Map<String, String>> read(Path csvPath) {
        List<Map<String, String>> rows = new ArrayList<>();
        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            br.mark(1);
            if (br.read() != 0xFEFF) {
                br.reset();
            }
            try (CSVReaderHeaderAware reader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = reader.readMap()) != null) {
                    rows.add(row);
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }
        return rows;
    }

    private static String text(Map<String, String> row, String column) {
        String value = row.get(column);
        return value == null || value.isBlank() ? null : value.trim();
    }
}
