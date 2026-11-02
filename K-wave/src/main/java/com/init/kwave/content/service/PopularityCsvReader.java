package com.init.kwave.content.service;

import com.opencsv.CSVReaderHeaderAware;
import com.opencsv.exceptions.CsvValidationException;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

// 곡·아티스트 인기 지표 CSV 를 {외부 ID: 청취자 수} 로 읽는다
public final class PopularityCsvReader {

    private PopularityCsvReader() {
    }

    // totalRows 는 CSV 행 수, invalidRows 는 ID 가 비었거나 청취자 수가 0 이상의 정수가 아닌 행 수
    public record Rows(Map<String, Integer> listeners, int totalRows, int invalidRows) {
    }

    public static Rows read(Path csvPath, String idColumn, String listenersColumn) {
        Map<String, Integer> listeners = new HashMap<>();
        int totalRows = 0;
        int invalidRows = 0;
        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            skipBom(br);
            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = csvReader.readMap()) != null) {
                    totalRows++;
                    String id = trimToNull(row.get(idColumn));
                    Integer value = parseListeners(row.get(listenersColumn));
                    if (id == null || value == null) {
                        invalidRows++;
                        continue;
                    }
                    listeners.put(id, value);
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }
        return new Rows(listeners, totalRows, invalidRows);
    }

    // 0 이상의 정수만 받는다 (int 범위를 넘지 않게 9자리까지)
    private static Integer parseListeners(String value) {
        String trimmed = trimToNull(value);
        if (trimmed == null || trimmed.length() > 9 || !trimmed.chars().allMatch(Character::isDigit)) {
            return null;
        }
        return Integer.valueOf(trimmed);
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
