package com.init.kwave.song.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.song.dto.SongGenreImportResult;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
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
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class SongGenreCsvImportService {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final TypeReference<Map<String, Double>> SCORES_TYPE = new TypeReference<>() {};

    private final SongRepository songRepository;

    // k_music_genre.csv 를 읽어 이미 적재된 곡(일반 곡 + OST)에 장르·분위기를 채운다.
    // 곡이 없는 행은 건너뛰고, 있는 곡은 매번 덮어쓴다
    @Transactional
    public SongGenreImportResult importGenreCsv(Path csvPath) {
        int totalProcessed = 0;
        int updated = 0;
        int skippedMissingSong = 0;

        // 행마다 조회하지 않도록 music_id -> 곡을 한 번에 올려 둔다
        Map<String, Song> songsByMusicId = new HashMap<>();
        songRepository.findAll().forEach(s -> songsByMusicId.put(s.getExternalMusicId(), s));

        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            skipBom(br);

            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = csvReader.readMap()) != null) {
                    totalProcessed++;

                    Song song = songsByMusicId.get(trimToNull(row.get("music_id")));
                    if (song == null) {
                        skippedMissingSong++;
                        continue;
                    }

                    song.updateGenreMood(
                            trimToNull(row.get("genre_main")),
                            trimToNull(row.get("genre_sub")),
                            parseScores(row.get("genre_scores")),
                            trimToNull(row.get("mood_main")),
                            parseScores(row.get("mood_scores"))
                    );
                    updated++;
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }

        SongGenreImportResult result = new SongGenreImportResult(totalProcessed, updated, skippedMissingSong);
        log.info("곡 장르·분위기 적재 완료: {}", result);
        return result;
    }

    // {"Dance": 0.73, ...} 형태의 점수 JSON 을 읽는다. 비었거나 형식이 다르면 null
    private static Map<String, Double> parseScores(String value) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            return null;
        }
        try {
            return OBJECT_MAPPER.readValue(trimmed, SCORES_TYPE);
        } catch (JsonProcessingException e) {
            log.warn("점수 JSON 형식 오류, null 로 저장: {}", trimmed);
            return null;
        }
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
