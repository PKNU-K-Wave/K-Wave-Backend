package com.init.kwave.foodscene.service;

import com.init.kwave.common.util.ImageUrls;
import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.food.entity.Food;
import com.init.kwave.food.repository.FoodRepository;
import com.init.kwave.foodscene.dto.FoodVideoResponse;
import com.init.kwave.foodscene.dto.VideoFoodResponse;
import com.init.kwave.foodscene.entity.FoodSceneTranslation;
import com.init.kwave.foodscene.repository.FoodSceneRepository;
import com.init.kwave.foodscene.repository.FoodSceneRow;
import com.init.kwave.foodscene.repository.FoodSceneTranslationRepository;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.VideoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

// 작품 속 음식 장면 조회. 영상 → 음식 연결(FOOD_IN)에 장면 설명을 붙여 요청 언어로 돌려준다
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FoodSceneService {

    public static final String RELATION_TYPE = "FOOD_IN";

    private final FoodSceneRepository foodSceneRepository;
    private final FoodSceneTranslationRepository translationRepository;
    private final ContentTranslationRepository contentTranslationRepository;
    private final FoodRepository foodRepository;
    private final VideoRepository videoRepository;

    // 연결 하나와 요청 언어 장면 설명 (번역이 없으면 한국어 원문, sceneLanguage = ko)
    public record SceneLink(Integer relationId, Integer videoContentId, Integer foodContentId,
                            String scene, String sceneLanguage) {
    }

    public List<SceneLink> scenesOfVideos(Collection<Integer> videoContentIds, String language) {
        if (videoContentIds.isEmpty()) {
            return List.of();
        }
        return localize(foodSceneRepository.findByVideoContentIdIn(videoContentIds), language);
    }

    public List<SceneLink> scenesOfFoods(Collection<Integer> foodContentIds, String language) {
        if (foodContentIds.isEmpty()) {
            return List.of();
        }
        return localize(foodSceneRepository.findByFoodContentIdIn(foodContentIds), language);
    }

    // 장면 설명이 있는 모든 연결 (채팅에서 질문 속 이름을 찾을 때, 수십 건 규모)
    public List<SceneLink> allScenes(String language) {
        return localize(foodSceneRepository.findAllRows(), language);
    }

    // 영상 상세: 이 작품에 나온 음식 (연결 순서대로). 연결이 없으면 빈 목록
    public List<VideoFoodResponse> foodsOfVideo(Integer videoContentId, String language) {
        List<SceneLink> links = scenesOfVideos(List.of(videoContentId), language);
        if (links.isEmpty()) {
            return List.of();
        }
        List<Integer> foodIds = links.stream().map(SceneLink::foodContentId).toList();
        Map<Integer, Food> foods = foodRepository.findAllById(foodIds).stream()
                .collect(Collectors.toMap(Food::getContentId, Function.identity()));
        Map<Integer, String> names = titles(foodIds, language);
        return links.stream()
                .filter(link -> foods.containsKey(link.foodContentId()))
                .map(link -> {
                    Food food = foods.get(link.foodContentId());
                    return new VideoFoodResponse(food.getContentId(), food.getContentId(),
                            names.getOrDefault(food.getContentId(), food.getName()), food.getName(),
                            food.getImageUrl(), link.scene(), link.sceneLanguage());
                })
                .toList();
    }

    // 음식 상세: 이 음식이 나온 작품 (투표 수 많은 순). 연결이 없으면 빈 목록
    public List<FoodVideoResponse> videosOfFood(Integer foodContentId, String language) {
        List<SceneLink> links = scenesOfFoods(List.of(foodContentId), language);
        if (links.isEmpty()) {
            return List.of();
        }
        List<Integer> videoIds = links.stream().map(SceneLink::videoContentId).toList();
        Map<Integer, Video> videos = videoRepository.findByContentIdIn(videoIds).stream()
                .collect(Collectors.toMap(Video::getContentId, Function.identity()));
        Map<Integer, String> titles = titles(videoIds, language);
        Comparator<SceneLink> byVotes = Comparator
                .comparing((SceneLink link) -> voteCount(videos.get(link.videoContentId()))).reversed()
                .thenComparing(SceneLink::videoContentId);
        return links.stream()
                .filter(link -> videos.containsKey(link.videoContentId()))
                .sorted(byVotes)
                .map(link -> {
                    Video video = videos.get(link.videoContentId());
                    return new FoodVideoResponse(video.getContentId(),
                            video.getContent().getSubcategory().getCode(),
                            titles.getOrDefault(video.getContentId(), video.getTitle()),
                            video.getReleaseDate() == null ? null : video.getReleaseDate().getYear(),
                            ImageUrls.posterThumb(video.getPosterUrl()),
                            link.scene(), link.sceneLanguage());
                })
                .toList();
    }

    // 요청 언어 제목(content_translation). 영상·음식은 한국어 행도 있어 한국어 요청에도 쓴다. 없으면 빠진다
    public Map<Integer, String> titles(Collection<Integer> contentIds, String language) {
        if (contentIds.isEmpty()) {
            return Map.of();
        }
        return contentTranslationRepository.findByContentIdInAndLanguage(List.copyOf(contentIds), language).stream()
                .collect(Collectors.toMap(ContentTranslation::getContentId, ContentTranslation::getTitle, (a, b) -> a));
    }

    // 한국어가 아니면 번역 장면 설명을 붙인다. 번역이 없으면 한국어 원문
    private List<SceneLink> localize(List<FoodSceneRow> rows, String language) {
        Map<Integer, String> translated = SupportedLanguage.KOREAN.equals(language) || rows.isEmpty()
                ? Map.of()
                : translationRepository.findByRelationIdInAndLanguage(
                                rows.stream().map(FoodSceneRow::relationId).toList(), language).stream()
                        .collect(Collectors.toMap(FoodSceneTranslation::getRelationId, FoodSceneTranslation::getScene));
        return rows.stream().map(row -> {
            String scene = translated.get(row.relationId());
            return scene == null
                    ? new SceneLink(row.relationId(), row.videoContentId(), row.foodContentId(), row.scene(), SupportedLanguage.KOREAN)
                    : new SceneLink(row.relationId(), row.videoContentId(), row.foodContentId(), scene, language);
        }).toList();
    }

    private static int voteCount(Video video) {
        return video == null || video.getVoteCount() == null ? 0 : video.getVoteCount();
    }
}
