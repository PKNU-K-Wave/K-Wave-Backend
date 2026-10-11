package com.init.kwave.video.service;

import com.init.kwave.content.entity.Content;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.video.dto.BackgroundImportResult;
import com.init.kwave.video.entity.VideoCulturalBackground;
import com.init.kwave.video.repository.VideoCulturalBackgroundRepository;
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
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class VideoBackgroundCsvImportService {

    private static final String DEFAULT_LANGUAGE = "ko";

    private enum Outcome { IMPORTED, SKIPPED_EMPTY, SKIPPED_NO_VIDEO, SKIPPED_EXISTING }

    private final ContentRepository contentRepository;
    private final VideoRepository videoRepository;
    private final VideoCulturalBackgroundRepository backgroundRepository;

    // 문화 배경 CSV 를 읽어 영상별 한국어 배경 설명으로 적재한다 (이미 있는 영상은 건너뜀)
    @Transactional
    public BackgroundImportResult importBackgroundCsv(Path csvPath) {
        Map<Outcome, Integer> counts = new EnumMap<>(Outcome.class);
        int totalProcessed = 0;

        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            skipBom(br);
            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = csvReader.readMap()) != null) {
                    totalProcessed++;
                    counts.merge(importRow(row), 1, Integer::sum);
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }

        BackgroundImportResult result = toResult(totalProcessed, counts);
        log.info("문화 배경 적재 완료: {}", result);
        return result;
    }

    // 한 행을 저장하고 처리 결과를 돌려준다
    private Outcome importRow(Map<String, String> row) {
        String text = trimToNull(row.get("한국적_배경_설명"));
        if (text == null) {
            return Outcome.SKIPPED_EMPTY;
        }
        Optional<Integer> contentId = findVideoContentId(row.get("작품_ID"));
        if (contentId.isEmpty()) {
            return Outcome.SKIPPED_NO_VIDEO;
        }
        if (backgroundRepository.existsByContentIdAndLanguage(contentId.get(), DEFAULT_LANGUAGE)) {
            return Outcome.SKIPPED_EXISTING;
        }
        backgroundRepository.save(VideoCulturalBackground.builder()
                .contentId(contentId.get())
                .language(DEFAULT_LANGUAGE)
                .backgroundText(text)
                .build());
        return Outcome.IMPORTED;
    }

    // 작품 ID(TMDB ID)로 영상의 content_id 를 찾는다. 숫자가 아니거나 영상이 없으면 비어 있다
    private Optional<Integer> findVideoContentId(String rawTmdbId) {
        String trimmed = trimToNull(rawTmdbId);
        if (trimmed == null || !trimmed.chars().allMatch(Character::isDigit)) {
            return Optional.empty();
        }
        return contentRepository.findByTmdbId(Long.valueOf(trimmed))
                .map(Content::getContentId)
                .filter(videoRepository::existsById);
    }

    private BackgroundImportResult toResult(int totalProcessed, Map<Outcome, Integer> counts) {
        return new BackgroundImportResult(
                totalProcessed,
                counts.getOrDefault(Outcome.IMPORTED, 0),
                counts.getOrDefault(Outcome.SKIPPED_EMPTY, 0),
                counts.getOrDefault(Outcome.SKIPPED_NO_VIDEO, 0),
                counts.getOrDefault(Outcome.SKIPPED_EXISTING, 0));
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
