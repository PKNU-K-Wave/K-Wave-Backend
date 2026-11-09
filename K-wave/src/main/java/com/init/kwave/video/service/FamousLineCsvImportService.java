package com.init.kwave.video.service;

import com.init.kwave.content.entity.Content;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.video.dto.FamousLineImportResult;
import com.init.kwave.video.entity.FamousLine;
import com.init.kwave.video.repository.FamousLineRepository;
import com.init.kwave.video.repository.VideoRepository;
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
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class FamousLineCsvImportService {

    private enum Outcome { INSERTED, UPDATED, SKIPPED_EMPTY, SKIPPED_NO_VIDEO, SKIPPED_INVALID_ORDER }

    private final ContentRepository contentRepository;
    private final VideoRepository videoRepository;
    private final FamousLineRepository famousLineRepository;

    // 명대사 CSV(작품_ID, 순번, 명대사)를 읽어 (content_id, 순번)으로 넣는다. 이미 있으면 대사만 새 값으로 바꾼다.
    // 화자·배우·상황설명·출처·검증 컬럼은 이번에는 넣지 않는다
    @Transactional
    public FamousLineImportResult importFamousLineCsv(Path csvPath) {
        Map<Outcome, Integer> counts = new EnumMap<>(Outcome.class);
        Map<String, Optional<Integer>> contentIdCache = new HashMap<>();
        int totalProcessed = 0;

        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            skipBom(br);
            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = csvReader.readMap()) != null) {
                    totalProcessed++;
                    counts.merge(importRow(row, contentIdCache), 1, Integer::sum);
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }

        FamousLineImportResult result = new FamousLineImportResult(
                totalProcessed,
                counts.getOrDefault(Outcome.INSERTED, 0),
                counts.getOrDefault(Outcome.UPDATED, 0),
                counts.getOrDefault(Outcome.SKIPPED_EMPTY, 0),
                counts.getOrDefault(Outcome.SKIPPED_NO_VIDEO, 0),
                counts.getOrDefault(Outcome.SKIPPED_INVALID_ORDER, 0));
        log.info("명대사 적재 완료: {}", result);
        return result;
    }

    // 한 행을 저장하고 처리 결과를 돌려준다
    private Outcome importRow(Map<String, String> row, Map<String, Optional<Integer>> contentIdCache) {
        String text = CsvValues.trimToNull(row.get("명대사"));
        if (text == null) {
            return Outcome.SKIPPED_EMPTY;
        }
        Integer lineOrder = CsvValues.positiveInt(row.get("순번"));
        if (lineOrder == null) {
            return Outcome.SKIPPED_INVALID_ORDER;
        }
        Optional<Integer> contentId = contentIdCache.computeIfAbsent(row.get("작품_ID"), this::findVideoContentId);
        if (contentId.isEmpty()) {
            return Outcome.SKIPPED_NO_VIDEO;
        }
        Optional<FamousLine> existing = famousLineRepository.findByContentIdAndLineOrder(contentId.get(), lineOrder);
        if (existing.isPresent()) {
            existing.get().changeText(text);
            return Outcome.UPDATED;
        }
        famousLineRepository.save(FamousLine.builder()
                .contentId(contentId.get())
                .lineOrder(lineOrder)
                .lineText(text)
                .build());
        return Outcome.INSERTED;
    }

    // 작품 ID(TMDB ID)로 영상의 content_id 를 찾는다. 숫자가 아니거나 영상이 없으면 비어 있다
    private Optional<Integer> findVideoContentId(String rawTmdbId) {
        String trimmed = CsvValues.trimToNull(rawTmdbId);
        if (trimmed == null || !trimmed.chars().allMatch(Character::isDigit)) {
            return Optional.empty();
        }
        return contentRepository.findByTmdbId(Long.valueOf(trimmed))
                .map(Content::getContentId)
                .filter(videoRepository::existsById);
    }

    // UTF-8 BOM 이 맨 앞에 있으면 건너뛴다
    private static void skipBom(BufferedReader br) throws IOException {
        br.mark(1);
        if (br.read() != 0xFEFF) {
            br.reset();
        }
    }
}
