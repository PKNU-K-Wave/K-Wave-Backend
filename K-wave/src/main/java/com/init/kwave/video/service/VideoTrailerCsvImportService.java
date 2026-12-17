package com.init.kwave.video.service;

import com.init.kwave.common.util.CsvRows;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.video.dto.VideoTrailerImportResult;
import com.init.kwave.video.entity.VideoTrailer;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.repository.VideoTrailerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

// 작품별 유튜브 예고편 적재. CSV 가 전체 목록이라 DB 를 CSV 와 같게 맞춘다 (추가·수정·CSV 에 없는 줄 삭제)
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoTrailerCsvImportService {

    private enum RowOutcome { VALID, SKIPPED_NO_VIDEO, SKIPPED_INVALID }

    private final ContentRepository contentRepository;
    private final VideoRepository videoRepository;
    private final VideoTrailerRepository trailerRepository;

    // k_video_trailer.csv(tmdb_id, video_type, video_title, youtube_key, kind, language, name)를 읽어 DB 를 CSV 와 같게 맞춘다.
    // 유효한 줄이 하나도 없으면 빈 파일로 보고 아무것도 바꾸지 않고 멈춘다
    @Transactional
    public VideoTrailerImportResult importTrailerCsv(Path csvPath) {
        Map<Integer, VideoTrailer> wanted = new LinkedHashMap<>();
        Map<RowOutcome, Integer> counts = new EnumMap<>(RowOutcome.class);
        Map<String, Integer> videoIds = new HashMap<>();
        int total = CsvRows.read(csvPath, row -> counts.merge(collectRow(row, videoIds, wanted), 1, Integer::sum));
        if (wanted.isEmpty()) {
            throw new IllegalArgumentException("유효한 예고편 줄이 없어 적재를 멈춤 (아무것도 지우지 않음): " + csvPath);
        }
        int[] changes = syncTrailers(wanted);
        VideoTrailerImportResult result = new VideoTrailerImportResult(total, changes[0], changes[1], changes[2],
                counts.getOrDefault(RowOutcome.SKIPPED_NO_VIDEO, 0), counts.getOrDefault(RowOutcome.SKIPPED_INVALID, 0));
        log.info("예고편 적재 완료: {}", result);
        return result;
    }

    // CSV 한 줄을 검사해 맞으면 wanted 에 담는다 (같은 작품이 또 나오면 나중 줄이 이긴다)
    private RowOutcome collectRow(Map<String, String> row, Map<String, Integer> videoIds, Map<Integer, VideoTrailer> wanted) {
        String youtubeKey = trimToNull(row.get("youtube_key"));
        String kind = trimToNull(row.get("kind"));
        String language = trimToNull(row.get("language"));
        if (!TrailerPolicy.isAllowed(youtubeKey, kind, language)) {
            return RowOutcome.SKIPPED_INVALID;
        }
        Integer videoId = videoId(row.get("tmdb_id"), videoIds);
        if (videoId == null) {
            return RowOutcome.SKIPPED_NO_VIDEO;
        }
        wanted.put(videoId, new VideoTrailer(videoId, youtubeKey, kind, language, TrailerPolicy.trimName(row.get("name"))));
        return RowOutcome.VALID;
    }

    // TMDB ID 로 영상 content_id 를 찾는다. 숫자가 아니거나 영상이 없으면 null
    private Integer videoId(String rawTmdbId, Map<String, Integer> cache) {
        String trimmed = trimToNull(rawTmdbId);
        if (trimmed == null || !trimmed.chars().allMatch(Character::isDigit)) {
            return null;
        }
        return cache.computeIfAbsent(trimmed, id -> contentRepository.findByTmdbId(Long.valueOf(id))
                .map(Content::getContentId)
                .filter(videoRepository::existsById)
                .orElse(null));
    }

    // wanted 와 DB 를 비교해 넣고·고치고·지운다. [추가, 수정, 삭제] 건수
    private int[] syncTrailers(Map<Integer, VideoTrailer> wanted) {
        Map<Integer, VideoTrailer> existing = trailerRepository.findAll().stream()
                .collect(Collectors.toMap(VideoTrailer::getContentId, Function.identity()));
        int inserted = 0;
        int updated = 0;
        for (VideoTrailer trailer : wanted.values()) {
            VideoTrailer current = existing.remove(trailer.getContentId());
            if (current == null) {
                trailerRepository.save(trailer);
                inserted++;
            } else if (current.changeTo(trailer)) {
                updated++;
            }
        }
        List<VideoTrailer> stale = List.copyOf(existing.values());
        trailerRepository.deleteAll(stale);
        return new int[]{inserted, updated, stale.size()};
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
