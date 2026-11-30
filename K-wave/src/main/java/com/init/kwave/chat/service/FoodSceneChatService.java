package com.init.kwave.chat.service;

import com.init.kwave.chat.dto.ChatContextRequest;
import com.init.kwave.chat.dto.ChatResponse;
import com.init.kwave.foodscene.dto.FoodVideoResponse;
import com.init.kwave.foodscene.dto.VideoFoodResponse;
import com.init.kwave.foodscene.service.FoodSceneService;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

// 작품 속 음식 질문 (#127). "기생충에 나온 음식"은 그 작품의 음식과 장면, "짜장면 나온 드라마"는 그 음식이 나온 작품과 장면으로 답한다.
// 저장된 연결(FOOD_IN)과 장면 설명만 템플릿에 넣고 LLM 은 부르지 않는다. 해당 질문이 아니면 비워서 다른 답변 경로로 넘긴다
@Service
@RequiredArgsConstructor
public class FoodSceneChatService {

    private static final String FOOD_WORDS = "foods?|dish(?:es)?|eat(?:s|ing)?|ate|meals?|음식|먹|요리|食べ|料理|食物|美食|吃";
    private static final String VIDEO_WORDS = "movies?|films?|dramas?|series|shows?|titles?|appear(?:s|ed)?|featur(?:e|es|ed)|scenes?"
            + "|영화|드라마|작품|나온|나오는|나와|장면|映画|ドラマ|作品|登場|シーン|出て|电影|電影|电视剧|電視劇|出现|出現|场景|場景";
    private static final Set<String> VIDEO_TYPES = Set.of("movie", "drama", "video");
    private static final int MAX_CARDS = 6;

    private final FoodSceneService foodSceneService;

    public Optional<ChatResponse> answer(String message, String lang, ChatContextRequest context) {
        if(ChatAnswerPolicy.answer(message,lang).isPresent())return Optional.empty();
        String q = message.toLowerCase(Locale.ROOT);
        boolean asksFood = CatalogIntent.has(q, FOOD_WORDS);
        boolean asksVideo = CatalogIntent.has(q, VIDEO_WORDS);
        if (!asksFood && !asksVideo) {
            return Optional.empty();
        }
        String contextType = context == null ? "" : Objects.toString(context.contentType(), "");
        Integer contextId = context == null ? null : context.contentId();
        boolean videoContext = VIDEO_TYPES.contains(contextType) && positive(contextId);
        boolean foodContext = "food".equals(contextType) && positive(contextId);

        List<FoodSceneService.SceneLink> links = foodSceneService.allScenes(lang);
        Integer namedVideo = named(q, links.stream().map(FoodSceneService.SceneLink::videoContentId).collect(Collectors.toSet()), lang);
        Integer namedFood = named(q, links.stream().map(FoodSceneService.SceneLink::foodContentId).collect(Collectors.toSet()), lang);

        // 작품 → 음식: 질문에 연결된 작품 이름이 있거나 작품 상세에서 연 대화에서 음식을 물을 때
        if (namedVideo != null && (asksFood || namedFood != null)) {
            return Optional.of(foodsOfVideo(namedVideo, lang));
        }
        if (videoContext && namedFood == null && asksFood && !foodContext) {
            return Optional.of(foodsOfVideo(contextId, lang));
        }
        // 음식 → 작품: 질문에 연결된 음식 이름이 있거나 음식 상세에서 연 대화에서 작품을 물을 때
        if (asksVideo && namedFood != null) {
            return Optional.of(videosOfFood(namedFood, lang));
        }
        if (asksVideo && foodContext && namedVideo == null) {
            return Optional.of(videosOfFood(contextId, lang));
        }
        return Optional.empty();
    }

    private ChatResponse foodsOfVideo(Integer videoContentId, String lang) {
        String title = title(videoContentId, lang);
        List<VideoFoodResponse> foods = foodSceneService.foodsOfVideo(videoContentId, lang);
        if (foods.isEmpty()) {
            return response(tr(lang,
                    "No food scene is recorded for " + title + " yet.",
                    "暂未记录《" + title + "》中的美食场景。",
                    "『" + title + "』に登場する料理のシーンはまだ登録されていません。"), List.of());
        }
        String lines = foods.stream().map(f -> "• " + f.name() + " — " + f.scene()).collect(Collectors.joining("\n"));
        List<RecommendationResponse> cards = foods.stream().limit(MAX_CARDS)
                .map(f -> new RecommendationResponse("food-" + f.foodId(), "food", f.foodId(), f.contentId(), f.name(),
                        title, f.imageUrl(), List.of(), f.scene(), 1, List.of("Food scene")))
                .toList();
        return response(tr(lang,
                "Foods that appear in " + title + ":",
                "《" + title + "》中出现的美食：",
                "『" + title + "』に登場する料理：") + "\n" + lines, cards);
    }

    private ChatResponse videosOfFood(Integer foodContentId, String lang) {
        String name = title(foodContentId, lang);
        List<FoodVideoResponse> videos = foodSceneService.videosOfFood(foodContentId, lang);
        if (videos.isEmpty()) {
            return response(tr(lang,
                    "No movie or drama scene with " + name + " is recorded yet.",
                    "暂未记录出现" + name + "的影视场景。",
                    name + "が登場する作品のシーンはまだ登録されていません。"), List.of());
        }
        String lines = videos.stream()
                .map(v -> "• " + v.title() + (v.year() == null ? "" : " (" + v.year() + ")") + " — " + v.scene())
                .collect(Collectors.joining("\n"));
        List<RecommendationResponse> cards = videos.stream().limit(MAX_CARDS)
                .map(v -> new RecommendationResponse("video-" + v.contentId(), v.type().toLowerCase(Locale.ROOT),
                        v.contentId(), v.contentId(), v.title(), v.year() == null ? "" : String.valueOf(v.year()),
                        v.posterThumbUrl(), List.of(), v.scene(), 1, List.of("Food scene")))
                .toList();
        return response(tr(lang,
                "Movies and dramas where " + name + " appears:",
                "出现" + name + "的电影和电视剧：",
                name + "が登場する映画・ドラマ：") + "\n" + lines, cards);
    }

    // 연결이 있는 콘텐츠 중 질문에 이름(요청 언어 또는 한국어)이 들어 있는 것. 여러 개면 가장 긴 이름
    private Integer named(String question, Set<Integer> contentIds, String lang) {
        if (contentIds.isEmpty()) {
            return null;
        }
        Map<Integer, String> localized = foodSceneService.titles(contentIds, lang);
        Map<Integer, String> korean = foodSceneService.titles(contentIds, "ko");
        record Match(Integer contentId, int length) {
        }
        return contentIds.stream()
                .flatMap(id -> java.util.stream.Stream.of(localized.get(id), korean.get(id))
                        .filter(Objects::nonNull)
                        .filter(name -> GroundedDiscoveryService.containsName(question, name))
                        .map(name -> new Match(id, name.length())))
                .max(Comparator.comparingInt(Match::length))
                .map(Match::contentId)
                .orElse(null);
    }

    private String title(Integer contentId, String lang) {
        return Optional.ofNullable(foodSceneService.titles(List.of(contentId), lang).get(contentId))
                .or(() -> Optional.ofNullable(foodSceneService.titles(List.of(contentId), "ko").get(contentId)))
                .orElse("");
    }

    private static boolean positive(Integer value) {
        return value != null && value > 0;
    }

    private static ChatResponse response(String text, List<RecommendationResponse> cards) {
        return new ChatResponse(text, cards, "catalog");
    }

    private static String tr(String lang, String en, String zh, String ja) {
        return switch (lang) {
            case "zh" -> zh;
            case "ja" -> ja;
            default -> en;
        };
    }
}
