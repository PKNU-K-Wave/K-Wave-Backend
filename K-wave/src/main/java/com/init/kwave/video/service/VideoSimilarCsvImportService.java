package com.init.kwave.video.service;

import com.init.kwave.common.util.CsvRows;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.video.dto.VideoSimilarImportResult;
import com.init.kwave.video.entity.VideoSimilar;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.repository.VideoSimilarRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 작품별 비슷한 작품 적재 (#167). CSV 가 전체 목록(작품마다 드라마·영화 각각 30편, 약 12만 줄)이라
 * 기존 줄을 모두 지우고 CSV 로 다시 채운다. 줄이 많아 엔티티 저장 대신 JDBC 일괄 삽입을 쓴다
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoSimilarCsvImportService {

    static final int BATCH_SIZE = 1000;
    private static final String INSERT = "INSERT INTO video_similar (content_id, similar_content_id, rank_no, score) VALUES (?, ?, ?, ?)";

    private enum RowOutcome { VALID, SKIPPED_NO_VIDEO, SKIPPED_INVALID }

    private final ContentRepository contentRepository;
    private final VideoRepository videoRepository;
    private final VideoSimilarRepository similarRepository;
    private final JdbcTemplate jdbcTemplate;

    // k_video_similar.csv(tmdb_id, video_type, similar_tmdb_id, similar_video_type, rank, score)를 읽어 DB 를 CSV 와 같게 맞춘다.
    // 유효한 줄이 하나도 없으면 빈 파일로 보고 아무것도 지우지 않고 멈춘다
    @Transactional
    public VideoSimilarImportResult importSimilarCsv(Path csvPath) {
        Map<VideoSimilar.Key, VideoSimilar> wanted = new LinkedHashMap<>();
        Map<RowOutcome, Integer> counts = new EnumMap<>(RowOutcome.class);
        Map<String, Integer> videoIds = new HashMap<>();
        int total = CsvRows.read(csvPath, row -> counts.merge(collectRow(row, videoIds, wanted), 1, Integer::sum));
        if (wanted.isEmpty()) {
            throw new IllegalArgumentException("유효한 비슷한 작품 줄이 없어 적재를 멈춤 (아무것도 지우지 않음): " + csvPath);
        }
        int before = (int) similarRepository.count();
        similarRepository.deleteAllInBatch();
        List<VideoSimilar> rows = List.copyOf(wanted.values());
        for (int from = 0; from < rows.size(); from += BATCH_SIZE) {
            List<VideoSimilar> chunk = rows.subList(from, Math.min(rows.size(), from + BATCH_SIZE));
            jdbcTemplate.batchUpdate(INSERT, chunk, chunk.size(), (statement, similar) -> {
                statement.setInt(1, similar.getContentId());
                statement.setInt(2, similar.getSimilarContentId());
                statement.setInt(3, similar.getRankNo());
                statement.setDouble(4, similar.getScore());
            });
        }
        VideoSimilarImportResult result = new VideoSimilarImportResult(total, rows.size(), before,
                counts.getOrDefault(RowOutcome.SKIPPED_NO_VIDEO, 0), counts.getOrDefault(RowOutcome.SKIPPED_INVALID, 0));
        log.info("비슷한 작품 적재 완료: {}", result);
        return result;
    }

    // CSV 한 줄을 검사해 맞으면 wanted 에 담는다 (같은 쌍이 또 나오면 나중 줄이 이긴다)
    private RowOutcome collectRow(Map<String, String> row, Map<String, Integer> videoIds, Map<VideoSimilar.Key, VideoSimilar> wanted) {
        Integer rank = positiveInt(row.get("rank"));
        Double score = score(row.get("score"));
        if (rank == null || score == null || !isNumber(row.get("tmdb_id")) || !isNumber(row.get("similar_tmdb_id"))) {
            return RowOutcome.SKIPPED_INVALID;
        }
        Integer videoId = videoId(row.get("tmdb_id"), videoIds);
        Integer similarId = videoId(row.get("similar_tmdb_id"), videoIds);
        if (videoId == null || similarId == null) {
            return RowOutcome.SKIPPED_NO_VIDEO;
        }
        if (videoId.equals(similarId)) {
            return RowOutcome.SKIPPED_INVALID;
        }
        wanted.put(new VideoSimilar.Key(videoId, similarId), new VideoSimilar(videoId, similarId, rank, score));
        return RowOutcome.VALID;
    }

    // TMDB ID 로 영상 content_id 를 찾는다. 영상이 없으면 null
    private Integer videoId(String rawTmdbId, Map<String, Integer> cache) {
        return cache.computeIfAbsent(rawTmdbId.trim(), id -> contentRepository.findByTmdbId(Long.valueOf(id))
                .map(Content::getContentId)
                .filter(videoRepository::existsById)
                .orElse(null));
    }

    private static boolean isNumber(String value) {
        return value != null && !value.isBlank() && value.trim().chars().allMatch(Character::isDigit);
    }

    private static Integer positiveInt(String value) {
        if (!isNumber(value) || value.trim().length() > 6) {
            return null;
        }
        int number = Integer.parseInt(value.trim());
        return number >= 1 ? number : null;
    }

    // 코사인 유사도는 -1 ~ 1
    private static Double score(String value) {
        try {
            double number = Double.parseDouble(value == null ? "" : value.trim());
            return Double.isFinite(number) && number >= -1 && number <= 1 ? number : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
