package com.init.kwave.filming.service;

import com.init.kwave.common.util.CsvRows;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.filming.dto.FilmingLocationImportResult;
import com.init.kwave.filming.dto.FilmingLocationTranslationImportResult;
import com.init.kwave.filming.entity.FilmingLocation;
import com.init.kwave.filming.entity.FilmingLocationTranslation;
import com.init.kwave.filming.repository.FilmingLocationRepository;
import com.init.kwave.filming.repository.FilmingLocationTranslationRepository;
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
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

// 작품 촬영지·번역 적재 (#173). 촬영지 CSV 가 전체 목록이라 DB 를 CSV 와 같게 맞춘다 (추가·수정·CSV 에 없는 곳 삭제)
@Slf4j
@Service
@RequiredArgsConstructor
public class FilmingLocationCsvImportService {

    private static final Set<String> TRANSLATED_LANGUAGES = Set.of("en", "ja", "zh");
    private static final int MAX_PLACE_NAME_LENGTH = 100;
    private static final int MAX_REGION_LENGTH = 10;
    private static final int MAX_SCENE_LENGTH = 500;
    private static final int MAX_URL_LENGTH = 500;
    private static final int MAX_TRANSLATED_NAME_LENGTH = 200;
    private static final int MAX_TRANSLATED_REGION_LENGTH = 50;
    private static final int MAX_TRANSLATED_SCENE_LENGTH = 1000;
    private static final int MAX_SOURCE_LENGTH = 50;

    private enum RowOutcome { VALID, SKIPPED_NO_VIDEO, SKIPPED_INVALID }

    private enum TranslationOutcome { INSERTED, UPDATED, UNCHANGED, SKIPPED_LANGUAGE, SKIPPED_EMPTY, SKIPPED_NO_PLACE }

    // 작품 + 장소 이름 (CSV 와 DB 를 맞출 때 쓰는 키)
    private record PlaceKey(Integer contentId, String placeName) {
    }

    private final ContentRepository contentRepository;
    private final VideoRepository videoRepository;
    private final FilmingLocationRepository locationRepository;
    private final FilmingLocationTranslationRepository translationRepository;

    // k_video_filming_location.csv(tmdb_id, video_title, place_name, place_name_en, region, scene, latitude, longitude,
    // image_url, map_url)를 읽어 DB 를 CSV 와 같게 맞춘다. 순서는 작품 안에서 CSV 에 나온 순서.
    // 유효한 줄이 하나도 없으면 빈 파일로 보고 아무것도 바꾸지 않고 멈춘다
    @Transactional
    public FilmingLocationImportResult importLocationCsv(Path csvPath) {
        Map<PlaceKey, FilmingLocation> wanted = new LinkedHashMap<>();
        Map<Integer, Integer> lastOrder = new HashMap<>();
        Map<RowOutcome, Integer> counts = new EnumMap<>(RowOutcome.class);
        Map<String, Integer> videoIds = new HashMap<>();
        int total = CsvRows.read(csvPath, row -> counts.merge(collectRow(row, videoIds, lastOrder, wanted), 1, Integer::sum));
        if (wanted.isEmpty()) {
            throw new IllegalArgumentException("유효한 촬영지 줄이 없어 적재를 멈춤 (아무것도 지우지 않음): " + csvPath);
        }
        int[] changes = syncLocations(wanted);
        FilmingLocationImportResult result = new FilmingLocationImportResult(total, changes[0], changes[1], changes[2],
                counts.getOrDefault(RowOutcome.SKIPPED_NO_VIDEO, 0), counts.getOrDefault(RowOutcome.SKIPPED_INVALID, 0));
        log.info("촬영지 적재 완료: {}", result);
        return result;
    }

    // k_video_filming_location_translation.csv(tmdb_id, place_name, language, name, region, scene, source)를 읽어
    // 번역을 넣는다. 이미 있으면 새 값으로 바꾼다. 촬영지가 아직 없는 줄은 건너뛴다
    @Transactional
    public FilmingLocationTranslationImportResult importTranslationCsv(Path csvPath) {
        Map<PlaceKey, Integer> locationIds = locationRepository.findAll().stream()
                .collect(Collectors.toMap(l -> new PlaceKey(l.getContentId(), l.getPlaceName()),
                        FilmingLocation::getLocationId));
        Map<FilmingLocationTranslation.Key, FilmingLocationTranslation> existing = translationRepository.findAll().stream()
                .collect(Collectors.toMap(t -> new FilmingLocationTranslation.Key(t.getLocationId(), t.getLanguage()),
                        Function.identity()));
        Map<TranslationOutcome, Integer> counts = new EnumMap<>(TranslationOutcome.class);
        Map<String, Integer> videoIds = new HashMap<>();
        int total = CsvRows.read(csvPath, row -> counts.merge(
                importTranslationRow(row, videoIds, locationIds, existing), 1, Integer::sum));
        FilmingLocationTranslationImportResult result = new FilmingLocationTranslationImportResult(total,
                counts.getOrDefault(TranslationOutcome.INSERTED, 0),
                counts.getOrDefault(TranslationOutcome.UPDATED, 0),
                counts.getOrDefault(TranslationOutcome.SKIPPED_LANGUAGE, 0),
                counts.getOrDefault(TranslationOutcome.SKIPPED_EMPTY, 0),
                counts.getOrDefault(TranslationOutcome.SKIPPED_NO_PLACE, 0));
        log.info("촬영지 번역 적재 완료: {}", result);
        return result;
    }

    // CSV 한 줄을 검사해 맞으면 wanted 에 담는다. 같은 작품에 같은 장소가 또 나오면 앞 줄만 쓴다
    private RowOutcome collectRow(Map<String, String> row, Map<String, Integer> videoIds,
                                  Map<Integer, Integer> lastOrder, Map<PlaceKey, FilmingLocation> wanted) {
        String placeName = trimToNull(row.get("place_name"));
        String mapUrl = httpsUrl(row.get("map_url"));
        if (placeName == null || placeName.length() > MAX_PLACE_NAME_LENGTH || mapUrl == null) {
            return RowOutcome.SKIPPED_INVALID;
        }
        Integer videoId = videoId(row.get("tmdb_id"), videoIds);
        if (videoId == null) {
            return RowOutcome.SKIPPED_NO_VIDEO;
        }
        PlaceKey key = new PlaceKey(videoId, placeName);
        if (wanted.containsKey(key)) {
            return RowOutcome.SKIPPED_INVALID;
        }
        String region = trimToNull(row.get("region"));
        Double latitude = parseDouble(row.get("latitude"));
        Double longitude = parseDouble(row.get("longitude"));
        boolean hasPoint = latitude != null && longitude != null;
        wanted.put(key, new FilmingLocation(videoId, placeName,
                region == null || region.length() > MAX_REGION_LENGTH ? null : region,
                truncate(trimToNull(row.get("scene")), MAX_SCENE_LENGTH),
                hasPoint ? latitude : null, hasPoint ? longitude : null,
                httpsUrl(row.get("image_url")), mapUrl, lastOrder.merge(videoId, 1, Integer::sum)));
        return RowOutcome.VALID;
    }

    // wanted 와 DB 를 비교해 넣고·고치고·지운다. [추가, 수정, 삭제] 건수
    private int[] syncLocations(Map<PlaceKey, FilmingLocation> wanted) {
        Map<PlaceKey, FilmingLocation> existing = locationRepository.findAll().stream()
                .collect(Collectors.toMap(l -> new PlaceKey(l.getContentId(), l.getPlaceName()), Function.identity()));
        int inserted = 0;
        int updated = 0;
        for (Map.Entry<PlaceKey, FilmingLocation> entry : wanted.entrySet()) {
            FilmingLocation current = existing.remove(entry.getKey());
            if (current == null) {
                locationRepository.save(entry.getValue());
                inserted++;
            } else if (current.changeTo(entry.getValue())) {
                updated++;
            }
        }
        List<FilmingLocation> stale = List.copyOf(existing.values());
        if (!stale.isEmpty()) {
            translationRepository.deleteByLocationIds(stale.stream().map(FilmingLocation::getLocationId).toList());
            locationRepository.deleteAll(stale);
        }
        return new int[]{inserted, updated, stale.size()};
    }

    private TranslationOutcome importTranslationRow(Map<String, String> row, Map<String, Integer> videoIds,
                                                    Map<PlaceKey, Integer> locationIds,
                                                    Map<FilmingLocationTranslation.Key, FilmingLocationTranslation> existing) {
        String language = trimToNull(row.get("language"));
        if (language == null || !TRANSLATED_LANGUAGES.contains(language)) {
            return TranslationOutcome.SKIPPED_LANGUAGE;
        }
        String name = truncate(trimToNull(row.get("name")), MAX_TRANSLATED_NAME_LENGTH);
        if (name == null) {
            return TranslationOutcome.SKIPPED_EMPTY;
        }
        Integer videoId = videoId(row.get("tmdb_id"), videoIds);
        Integer locationId = videoId == null ? null
                : locationIds.get(new PlaceKey(videoId, trimToNull(row.get("place_name"))));
        if (locationId == null) {
            return TranslationOutcome.SKIPPED_NO_PLACE;
        }
        String region = truncate(trimToNull(row.get("region")), MAX_TRANSLATED_REGION_LENGTH);
        String scene = truncate(trimToNull(row.get("scene")), MAX_TRANSLATED_SCENE_LENGTH);
        String source = truncate(trimToNull(row.get("source")), MAX_SOURCE_LENGTH);
        FilmingLocationTranslation.Key key = new FilmingLocationTranslation.Key(locationId, language);
        FilmingLocationTranslation current = existing.get(key);
        if (current != null) {
            return current.update(name, region, scene, source) ? TranslationOutcome.UPDATED : TranslationOutcome.UNCHANGED;
        }
        existing.put(key, translationRepository.save(
                new FilmingLocationTranslation(locationId, language, name, region, scene, source)));
        return TranslationOutcome.INSERTED;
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

    // https 주소만 받는다 (화면이 https 라 http 사진은 섞인 콘텐츠로 막힘). 아니면 null
    private static String httpsUrl(String value) {
        String url = trimToNull(value);
        return url != null && url.startsWith("https://") && url.length() <= MAX_URL_LENGTH ? url : null;
    }

    private static Double parseDouble(String value) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            return null;
        }
        try {
            double parsed = Double.parseDouble(trimmed);
            return Double.isFinite(parsed) ? parsed : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String truncate(String value, int maxLength) {
        return value == null || value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
