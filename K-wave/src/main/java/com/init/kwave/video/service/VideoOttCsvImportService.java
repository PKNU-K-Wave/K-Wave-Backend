package com.init.kwave.video.service;

import com.init.kwave.common.util.CsvRows;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.video.dto.VideoOttImportResult;
import com.init.kwave.video.entity.VideoOttLink;
import com.init.kwave.video.repository.VideoOttLinkRepository;
import com.init.kwave.video.repository.VideoRepository;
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

// 작품별 OTT 바로가기 적재. CSV 가 전체 목록이라 DB 를 CSV 와 같게 맞춘다 (추가·수정·CSV 에 없는 줄 삭제)
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoOttCsvImportService {

    private enum RowOutcome { VALID, SKIPPED_NO_VIDEO, SKIPPED_INVALID }

    private final ContentRepository contentRepository;
    private final VideoRepository videoRepository;
    private final VideoOttLinkRepository ottLinkRepository;

    // k_video_ott.csv(tmdb_id, video_title, provider, url, wikidata_id)를 읽어 DB 를 CSV 와 같게 맞춘다.
    // 유효한 줄이 하나도 없으면 빈 파일로 보고 아무것도 바꾸지 않고 멈춘다
    @Transactional
    public VideoOttImportResult importOttCsv(Path csvPath) {
        Map<VideoOttLink.Key, VideoOttLink> wanted = new LinkedHashMap<>();
        Map<RowOutcome, Integer> counts = new EnumMap<>(RowOutcome.class);
        Map<String, Integer> videoIds = new HashMap<>();
        int total = CsvRows.read(csvPath, row -> counts.merge(collectRow(row, videoIds, wanted), 1, Integer::sum));
        if (wanted.isEmpty()) {
            throw new IllegalArgumentException("유효한 OTT 줄이 없어 적재를 멈춤 (아무것도 지우지 않음): " + csvPath);
        }
        int[] changes = syncLinks(wanted);
        VideoOttImportResult result = new VideoOttImportResult(total, changes[0], changes[1], changes[2],
                counts.getOrDefault(RowOutcome.SKIPPED_NO_VIDEO, 0), counts.getOrDefault(RowOutcome.SKIPPED_INVALID, 0));
        log.info("OTT 바로가기 적재 완료: {}", result);
        return result;
    }

    // CSV 한 줄을 검사해 맞으면 wanted 에 담는다 (같은 작품·OTT 가 또 나오면 나중 줄이 이긴다)
    private RowOutcome collectRow(Map<String, String> row, Map<String, Integer> videoIds,
                                  Map<VideoOttLink.Key, VideoOttLink> wanted) {
        String provider = trimToNull(row.get("provider"));
        String url = trimToNull(row.get("url"));
        if (!OttLinkPolicy.isAllowed(provider, url)) {
            return RowOutcome.SKIPPED_INVALID;
        }
        Integer videoId = videoId(row.get("tmdb_id"), videoIds);
        if (videoId == null) {
            return RowOutcome.SKIPPED_NO_VIDEO;
        }
        wanted.put(new VideoOttLink.Key(videoId, provider), new VideoOttLink(videoId, provider, url));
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
    private int[] syncLinks(Map<VideoOttLink.Key, VideoOttLink> wanted) {
        Map<VideoOttLink.Key, VideoOttLink> existing = ottLinkRepository.findAll().stream()
                .collect(Collectors.toMap(l -> new VideoOttLink.Key(l.getContentId(), l.getProvider()), Function.identity()));
        int inserted = 0;
        int updated = 0;
        for (Map.Entry<VideoOttLink.Key, VideoOttLink> entry : wanted.entrySet()) {
            VideoOttLink current = existing.remove(entry.getKey());
            if (current == null) {
                ottLinkRepository.save(entry.getValue());
                inserted++;
            } else if (current.changeUrl(entry.getValue().getUrl())) {
                updated++;
            }
        }
        List<VideoOttLink> stale = List.copyOf(existing.values());
        ottLinkRepository.deleteAll(stale);
        return new int[]{inserted, updated, stale.size()};
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
