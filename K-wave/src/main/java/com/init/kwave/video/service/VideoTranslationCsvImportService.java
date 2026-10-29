package com.init.kwave.video.service;

import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.video.dto.TranslationImportResult;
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
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class VideoTranslationCsvImportService {

    // 한국어(ko) 원문은 영상 기본 CSV 가 관리하므로 번역 적재로는 덮어쓰지 않는다
    private static final Set<String> TRANSLATED_LANGUAGES = Set.of("en", "zh", "ja");

    private enum Outcome { INSERTED, UPDATED, SKIPPED_LANGUAGE, SKIPPED_EMPTY, SKIPPED_NO_VIDEO }

    private final ContentRepository contentRepository;
    private final VideoRepository videoRepository;
    private final ContentTranslationRepository contentTranslationRepository;

    // 작품 번역 CSV(tmdb_id, language, title, description)를 읽어 en/zh/ja 번역을 넣거나 새 값으로 바꾼다
    @Transactional
    public TranslationImportResult importTranslationCsv(Path csvPath) {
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

        TranslationImportResult result = toResult(totalProcessed, counts);
        log.info("작품 번역 적재 완료: {}", result);
        return result;
    }

    // 한 행을 저장하고 처리 결과를 돌려준다
    private Outcome importRow(Map<String, String> row, Map<String, Optional<Integer>> contentIdCache) {
        String language = trimToNull(row.get("language"));
        if (language == null || !TRANSLATED_LANGUAGES.contains(language)) {
            return Outcome.SKIPPED_LANGUAGE;
        }
        String title = trimToNull(row.get("title"));
        if (title == null) {
            return Outcome.SKIPPED_EMPTY;
        }
        Optional<Integer> contentId = contentIdCache.computeIfAbsent(row.get("tmdb_id"), this::findVideoContentId);
        if (contentId.isEmpty()) {
            return Outcome.SKIPPED_NO_VIDEO;
        }
        return saveTranslation(contentId.get(), language, title, trimToNull(row.get("description")));
    }

    // 같은 언어 번역이 있으면 새 값으로 바꾸고, 없으면 새로 넣는다
    private Outcome saveTranslation(Integer contentId, String language, String title, String description) {
        Optional<ContentTranslation> existing = contentTranslationRepository.findByContentIdAndLanguage(contentId, language);
        if (existing.isPresent()) {
            existing.get().changeText(title, description);
            return Outcome.UPDATED;
        }
        contentTranslationRepository.save(ContentTranslation.builder()
                .contentId(contentId)
                .language(language)
                .title(title)
                .description(description)
                .build());
        return Outcome.INSERTED;
    }

    // TMDB ID 로 영상의 content_id 를 찾는다. 숫자가 아니거나 영상이 없으면 비어 있다
    private Optional<Integer> findVideoContentId(String rawTmdbId) {
        String trimmed = trimToNull(rawTmdbId);
        if (trimmed == null || !trimmed.chars().allMatch(Character::isDigit)) {
            return Optional.empty();
        }
        return contentRepository.findByTmdbId(Long.valueOf(trimmed))
                .map(Content::getContentId)
                .filter(videoRepository::existsById);
    }

    private TranslationImportResult toResult(int totalProcessed, Map<Outcome, Integer> counts) {
        return new TranslationImportResult(
                totalProcessed,
                counts.getOrDefault(Outcome.INSERTED, 0),
                counts.getOrDefault(Outcome.UPDATED, 0),
                counts.getOrDefault(Outcome.SKIPPED_LANGUAGE, 0),
                counts.getOrDefault(Outcome.SKIPPED_EMPTY, 0),
                counts.getOrDefault(Outcome.SKIPPED_NO_VIDEO, 0));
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
