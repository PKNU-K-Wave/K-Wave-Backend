package com.init.kwave.foodscene.service;

import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.foodscene.dto.FoodSceneImportResult;
import com.init.kwave.foodscene.dto.FoodSceneTranslationImportResult;
import com.init.kwave.foodscene.entity.FoodScene;
import com.init.kwave.foodscene.entity.FoodSceneTranslation;
import com.init.kwave.foodscene.repository.FoodSceneRepository;
import com.init.kwave.foodscene.repository.FoodSceneTranslationRepository;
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
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

// 작품 속 음식 장면 적재. 영상 → 음식 FOOD_IN 연결을 만들고 장면 설명·출처·번역을 붙인다
@Slf4j
@Service
@RequiredArgsConstructor
public class FoodSceneCsvImportService {

    // 한국어(ko) 원문은 food_scene.scene 이 관리하므로 번역 적재로는 넣지 않는다
    private static final Set<String> TRANSLATED_LANGUAGES = Set.of("en", "zh", "ja");
    private static final int MAX_SCENE_LENGTH = 300;
    private static final int MAX_TRANSLATED_SCENE_LENGTH = 500;
    private static final int MAX_URL_LENGTH = 500;
    private static final int MAX_SOURCE_LENGTH = 50;

    private enum SceneOutcome { INSERTED, UPDATED, SKIPPED_NO_VIDEO, SKIPPED_NO_FOOD, SKIPPED_INVALID }

    private enum TranslationOutcome { INSERTED, UPDATED, SKIPPED_LANGUAGE, SKIPPED_EMPTY, SKIPPED_NO_SCENE }

    private final ContentRepository contentRepository;
    private final ContentRelationRepository contentRelationRepository;
    private final VideoRepository videoRepository;
    private final FoodRepository foodRepository;
    private final FoodSceneRepository foodSceneRepository;
    private final FoodSceneTranslationRepository translationRepository;

    // 한 번의 적재 동안 쓰는 조회 캐시
    private final class Lookup {
        private final Map<String, Integer> foodIds = foodRepository.findAll().stream()
                .collect(Collectors.toMap(Food::getExternalFoodId, Food::getContentId, (a, b) -> a));
        private final Map<String, Integer> relationIds = contentRelationRepository.findByRelationType(FoodSceneService.RELATION_TYPE)
                .stream()
                .collect(Collectors.toMap(r -> key(r.getSourceContentId(), r.getTargetContentId()), ContentRelation::getRelationId, (a, b) -> a));
        private final Map<String, Integer> videoIds = new HashMap<>();

        // TMDB ID 로 영상 content_id 를 찾는다. 숫자가 아니거나 영상이 없으면 null
        private Integer videoId(String rawTmdbId) {
            String trimmed = trimToNull(rawTmdbId);
            if (trimmed == null || !trimmed.chars().allMatch(Character::isDigit)) {
                return null;
            }
            return videoIds.computeIfAbsent(trimmed, id -> contentRepository.findByTmdbId(Long.valueOf(id))
                    .map(Content::getContentId)
                    .filter(videoRepository::existsById)
                    .orElse(null));
        }

        private Integer foodId(String rawFoodId) {
            String trimmed = trimToNull(rawFoodId);
            return trimmed == null ? null : foodIds.get(trimmed);
        }
    }

    // k_video_food.csv(tmdb_id, video_title, food_id, food_name, scene, source_url)를 읽는다.
    // 연결이 없으면 FOOD_IN 을 만들고, 장면 설명·출처는 다시 적재하면 새 값으로 바꾼다. 영상·음식이 없으면 건너뛴다
    @Transactional
    public FoodSceneImportResult importSceneCsv(Path csvPath) {
        Lookup lookup = new Lookup();
        Map<Integer, FoodScene> scenes = foodSceneRepository.findAll().stream()
                .collect(Collectors.toMap(FoodScene::getRelationId, Function.identity()));
        Map<SceneOutcome, Integer> counts = new EnumMap<>(SceneOutcome.class);
        int[] relationsCreated = {0};

        int total = readRows(csvPath, row -> counts.merge(
                importSceneRow(row, lookup, scenes, relationsCreated), 1, Integer::sum));

        FoodSceneImportResult result = new FoodSceneImportResult(
                total,
                relationsCreated[0],
                counts.getOrDefault(SceneOutcome.INSERTED, 0),
                counts.getOrDefault(SceneOutcome.UPDATED, 0),
                counts.getOrDefault(SceneOutcome.SKIPPED_NO_VIDEO, 0),
                counts.getOrDefault(SceneOutcome.SKIPPED_NO_FOOD, 0),
                counts.getOrDefault(SceneOutcome.SKIPPED_INVALID, 0));
        log.info("작품 속 음식 장면 적재 완료: {}", result);
        return result;
    }

    // k_video_food_translation.csv(tmdb_id, food_id, language, scene, source)를 읽어 장면 설명 번역을 넣는다.
    // 이미 있으면 새 값으로 바꾼다. 장면이 아직 없는 연결은 건너뛴다
    @Transactional
    public FoodSceneTranslationImportResult importTranslationCsv(Path csvPath) {
        Lookup lookup = new Lookup();
        Set<Integer> sceneIds = foodSceneRepository.findAll().stream()
                .map(FoodScene::getRelationId).collect(Collectors.toSet());
        Map<FoodSceneTranslation.Key, FoodSceneTranslation> existing = translationRepository.findAll().stream()
                .collect(Collectors.toMap(t -> new FoodSceneTranslation.Key(t.getRelationId(), t.getLanguage()), Function.identity()));
        Map<TranslationOutcome, Integer> counts = new EnumMap<>(TranslationOutcome.class);

        int total = readRows(csvPath, row -> counts.merge(
                importTranslationRow(row, lookup, sceneIds, existing), 1, Integer::sum));

        FoodSceneTranslationImportResult result = new FoodSceneTranslationImportResult(
                total,
                counts.getOrDefault(TranslationOutcome.INSERTED, 0),
                counts.getOrDefault(TranslationOutcome.UPDATED, 0),
                counts.getOrDefault(TranslationOutcome.SKIPPED_LANGUAGE, 0),
                counts.getOrDefault(TranslationOutcome.SKIPPED_EMPTY, 0),
                counts.getOrDefault(TranslationOutcome.SKIPPED_NO_SCENE, 0));
        log.info("작품 속 음식 장면 번역 적재 완료: {}", result);
        return result;
    }

    private SceneOutcome importSceneRow(Map<String, String> row, Lookup lookup,
                                       Map<Integer, FoodScene> scenes, int[] relationsCreated) {
        String scene = truncate(trimToNull(row.get("scene")), MAX_SCENE_LENGTH);
        if (scene == null || trimToNull(row.get("tmdb_id")) == null || trimToNull(row.get("food_id")) == null) {
            return SceneOutcome.SKIPPED_INVALID;
        }
        Integer videoId = lookup.videoId(row.get("tmdb_id"));
        if (videoId == null) {
            return SceneOutcome.SKIPPED_NO_VIDEO;
        }
        Integer foodId = lookup.foodId(row.get("food_id"));
        if (foodId == null) {
            return SceneOutcome.SKIPPED_NO_FOOD;
        }
        Integer relationId = lookup.relationIds.get(key(videoId, foodId));
        if (relationId == null) {
            relationId = contentRelationRepository.save(ContentRelation.builder()
                    .sourceContentId(videoId)
                    .targetContentId(foodId)
                    .relationType(FoodSceneService.RELATION_TYPE)
                    .build()).getRelationId();
            lookup.relationIds.put(key(videoId, foodId), relationId);
            relationsCreated[0]++;
        }
        String sourceUrl = truncate(trimToNull(row.get("source_url")), MAX_URL_LENGTH);
        FoodScene existing = scenes.get(relationId);
        if (existing != null) {
            existing.update(scene, sourceUrl);
            return SceneOutcome.UPDATED;
        }
        scenes.put(relationId, foodSceneRepository.save(new FoodScene(relationId, scene, sourceUrl)));
        return SceneOutcome.INSERTED;
    }

    private TranslationOutcome importTranslationRow(Map<String, String> row, Lookup lookup, Set<Integer> sceneIds,
                                                    Map<FoodSceneTranslation.Key, FoodSceneTranslation> existing) {
        String language = trimToNull(row.get("language"));
        if (language == null || !TRANSLATED_LANGUAGES.contains(language)) {
            return TranslationOutcome.SKIPPED_LANGUAGE;
        }
        String scene = truncate(trimToNull(row.get("scene")), MAX_TRANSLATED_SCENE_LENGTH);
        if (scene == null) {
            return TranslationOutcome.SKIPPED_EMPTY;
        }
        Integer videoId = lookup.videoId(row.get("tmdb_id"));
        Integer foodId = lookup.foodId(row.get("food_id"));
        Integer relationId = videoId == null || foodId == null ? null : lookup.relationIds.get(key(videoId, foodId));
        if (relationId == null || !sceneIds.contains(relationId)) {
            return TranslationOutcome.SKIPPED_NO_SCENE;
        }
        String source = truncate(trimToNull(row.get("source")), MAX_SOURCE_LENGTH);
        FoodSceneTranslation.Key key = new FoodSceneTranslation.Key(relationId, language);
        FoodSceneTranslation translation = existing.get(key);
        if (translation != null) {
            translation.update(scene, source);
            return TranslationOutcome.UPDATED;
        }
        existing.put(key, translationRepository.save(new FoodSceneTranslation(relationId, language, scene, source)));
        return TranslationOutcome.INSERTED;
    }

    // CSV 를 머리글 기준으로 한 줄씩 읽어 넘기고, 읽은 행 수를 돌려준다
    private static int readRows(Path csvPath, Consumer<Map<String, String>> handler) {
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

    private static String key(Integer videoContentId, Integer foodContentId) {
        return videoContentId + ":" + foodContentId;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String truncate(String value, int maxLength) {
        return value == null || value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    // UTF-8 BOM 이 맨 앞에 있으면 건너뛴다
    private static void skipBom(BufferedReader br) throws IOException {
        br.mark(1);
        if (br.read() != 0xFEFF) {
            br.reset();
        }
    }
}
