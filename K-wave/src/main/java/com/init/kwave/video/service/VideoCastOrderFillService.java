package com.init.kwave.video.service;

import com.init.kwave.video.dto.CastOrderFillResult;
import com.init.kwave.video.entity.Actor;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.VideoActorRepository;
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
import java.util.HashMap;
import java.util.Map;

// 이미 적재된 DB 의 출연 행에 CSV 배우1~배우5 순서를 출연 순서로 채운다 (DB 를 비우지 않고 보정).
// 같은 CSV 의 감독_ID 로 비어 있는 영상의 감독 TMDB 인물 ID 도 채운다 (#116)
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoCastOrderFillService {

    private static final int MAX_CAST = 5;

    private final VideoRepository videoRepository;
    private final ActorRepository actorRepository;
    private final VideoActorRepository videoActorRepository;

    // 집계용 가변 카운터
    private static final class Counts {
        private int totalRows, filled, unchanged, skippedNoVideo, skippedNoActor, directorsFilled;
    }

    // CSV 를 읽어 순서가 비어 있는 출연 행만 채운다. 이미 순서가 있으면 건드리지 않아 여러 번 실행해도 안전하다
    @Transactional
    public CastOrderFillResult fillCastOrder(Path csvPath) {
        Map<Long, Video> videoByTmdbId = loadVideoByTmdbId();
        Map<Long, Integer> actorIdByTmdbId = loadActorIdByTmdbId();
        Counts counts = new Counts();

        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            skipBom(br);
            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = csvReader.readMap()) != null) {
                    counts.totalRows++;
                    fillRow(row, videoByTmdbId, actorIdByTmdbId, counts);
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }

        CastOrderFillResult result = new CastOrderFillResult(counts.totalRows, counts.filled,
                counts.unchanged, counts.skippedNoVideo, counts.skippedNoActor, counts.directorsFilled);
        log.info("출연 순서 보정 완료: {}", result);
        return result;
    }

    // 한 행(작품)의 배우1~배우5 에 순서 1~5 를 채운다
    private void fillRow(Map<String, String> row, Map<Long, Video> videoByTmdbId,
                         Map<Long, Integer> actorIdByTmdbId, Counts counts) {
        Video video = videoByTmdbId.get(parseId(row.get("ID")));
        if (video == null) {
            counts.skippedNoVideo++;
            return;
        }
        Integer contentId = video.getContentId();
        if (video.fillDirectorTmdbId(parseId(row.get("감독_ID")))) {
            counts.directorsFilled++;
        }
        for (int order = 1; order <= MAX_CAST; order++) {
            if (isBlank(row.get("배우" + order + "_이름"))) {
                continue;
            }
            Integer actorId = actorIdByTmdbId.get(parseId(row.get("배우" + order + "_ID")));
            if (actorId == null) {
                counts.skippedNoActor++;
            } else if (videoActorRepository.fillCastOrder(actorId, contentId, order) > 0) {
                counts.filled++;
            } else {
                counts.unchanged++;
            }
        }
    }

    private Map<Long, Video> loadVideoByTmdbId() {
        Map<Long, Video> map = new HashMap<>();
        for (Video video : videoRepository.findAll()) {
            Long tmdbId = video.getContent().getTmdbId();
            if (tmdbId != null) {
                map.put(tmdbId, video);
            }
        }
        return map;
    }

    private Map<Long, Integer> loadActorIdByTmdbId() {
        Map<Long, Integer> map = new HashMap<>();
        for (Actor actor : actorRepository.findAll()) {
            if (actor.getTmdbPersonId() != null) {
                map.put(actor.getTmdbPersonId(), actor.getActorId());
            }
        }
        return map;
    }

    // 숫자가 아니거나 비어 있으면 null
    private static Long parseId(String value) {
        if (isBlank(value) || !value.trim().chars().allMatch(Character::isDigit)) {
            return null;
        }
        return Long.valueOf(value.trim());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static void skipBom(BufferedReader br) throws IOException {
        br.mark(1);
        if (br.read() != 0xFEFF) {
            br.reset();
        }
    }
}
