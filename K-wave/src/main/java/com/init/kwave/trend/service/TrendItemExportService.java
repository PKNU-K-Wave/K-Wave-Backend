package com.init.kwave.trend.service;

import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemTranslation;
import com.init.kwave.trend.repository.TrendItemRepository;
import com.init.kwave.trend.repository.TrendItemTranslationRepository;
import com.opencsv.CSVWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.StringWriter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// DB 의 유행 아이템·번역을 적재 CSV 와 같은 형식으로 내보낸다 (후보 승인으로 DB 가 원본이 되어 데이터 저장소 백업용)
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TrendItemExportService {

    // 엑셀에서 한글이 깨지지 않게 BOM 을 붙인다 (적재 쪽은 BOM 을 건너뛴다)
    private static final String BOM = "﻿";
    private static final String[] ITEM_HEADER = {"item_id", "name", "name_romanized", "category", "search_keywords",
            "description", "example", "example_romanized", "reference_url", "image_url", "image_author", "image_license",
            "image_source_url", "started_on"};
    private static final String[] TRANSLATION_HEADER = {"item_id", "language", "name", "description", "example_meaning",
            "machine_translated"};

    private final TrendItemRepository itemRepository;
    private final TrendItemTranslationRepository translationRepository;

    public String itemsCsv() {
        return csv(ITEM_HEADER, items().stream().map(i -> new String[]{
                i.getExternalItemId(), i.getName(), i.getNameRomanized(), i.getCategory().name(), i.getSearchKeywords(),
                i.getDescription(), i.getExample(), i.getExampleRomanized(), i.getReferenceUrl(), i.getImageUrl(),
                i.getImageAuthor(), i.getImageLicense(), i.getImageSourceUrl(), i.getStartedOn().toString()}).toList());
    }

    public String translationsCsv() {
        Map<Integer, String> externalIds = items().stream()
                .collect(Collectors.toMap(TrendItem::getTrendItemId, TrendItem::getExternalItemId));
        List<String[]> rows = translationRepository.findAll().stream()
                .filter(t -> externalIds.containsKey(t.getTrendItemId()))
                .sorted(Comparator.comparing((TrendItemTranslation t) -> externalIds.getOrDefault(t.getTrendItemId(), ""))
                        .thenComparing(TrendItemTranslation::getLanguage))
                .map(t -> new String[]{externalIds.get(t.getTrendItemId()), t.getLanguage(), t.getName(), t.getDescription(),
                        t.getExampleMeaning(), t.isMachineTranslated() ? "Y" : "N"})
                .toList();
        return csv(TRANSLATION_HEADER, rows);
    }

    // 내린 아이템은 데이터 저장소로 내보내지 않는다 (다시 적재하면 공개되므로)
    private List<TrendItem> items() {
        return itemRepository.findAll().stream().filter(item -> !item.isHidden())
                .sorted(Comparator.comparing(TrendItem::getExternalItemId)).toList();
    }

    private static String csv(String[] header, List<String[]> rows) {
        StringWriter out = new StringWriter();
        out.write(BOM);
        try (CSVWriter writer = new CSVWriter(out, ',', CSVWriter.DEFAULT_QUOTE_CHARACTER,
                CSVWriter.DEFAULT_ESCAPE_CHARACTER, "\n")) {
            writer.writeNext(header, false);
            rows.forEach(row -> writer.writeNext(java.util.Arrays.stream(row).map(v -> v == null ? "" : v)
                    .toArray(String[]::new), false));
        } catch (Exception e) {
            throw new IllegalStateException("CSV 만들기 실패", e);
        }
        return out.toString();
    }
}
