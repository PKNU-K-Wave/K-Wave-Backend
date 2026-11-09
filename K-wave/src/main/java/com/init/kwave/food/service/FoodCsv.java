package com.init.kwave.food.service;

import com.opencsv.CSVReaderHeaderAware;
import com.opencsv.exceptions.CsvValidationException;

import java.io.BufferedReader;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// K-Food CSV 적재 서비스들이 같이 쓰는 읽기·값 변환
final class FoodCsv {

    private FoodCsv() {
    }

    // 머리글 기준으로 모든 행을 읽는다 (UTF-8 BOM 은 건너뛴다)
    static List<Map<String, String>> read(Path csvPath) {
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

    static String text(Map<String, String> row, String column) {
        String value = row.get(column);
        return value == null || value.isBlank() ? null : value.trim();
    }

    static BigDecimal decimal(Map<String, String> row, String column) {
        String value = text(row, column);
        return value == null ? null : new BigDecimal(value);
    }

    // "12" 와 "12.0" 을 모두 받는다
    static Integer integer(Map<String, String> row, String column) {
        BigDecimal value = decimal(row, column);
        return value == null ? null : value.intValue();
    }

    static boolean yes(Map<String, String> row, String column) {
        return "Y".equalsIgnoreCase(text(row, column));
    }
}
