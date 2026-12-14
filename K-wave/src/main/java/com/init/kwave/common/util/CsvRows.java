package com.init.kwave.common.util;

import com.opencsv.CSVReaderHeaderAware;
import com.opencsv.exceptions.CsvValidationException;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Consumer;

// 머리글이 있는 UTF-8 CSV 를 한 줄씩 {칸 이름: 값} 으로 읽는 도우미 (맨 앞 BOM 은 건너뜀)
public final class CsvRows {

    private CsvRows() {
    }

    // CSV 를 머리글 기준으로 한 줄씩 읽어 넘기고, 읽은 행 수를 돌려준다
    public static int read(Path csvPath, Consumer<Map<String, String>> handler) {
        int total = 0;
        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            skipBom(br);
            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = csvReader.readMap()) != null) {
                    total++;
                    handler.accept(row);
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }
        return total;
    }

    // UTF-8 BOM 이 맨 앞에 있으면 건너뛴다
    private static void skipBom(BufferedReader br) throws IOException {
        br.mark(1);
        if (br.read() != 0xFEFF) {
            br.reset();
        }
    }
}
