package com.init.kwave.chat.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.chat.client.OpenAiChatClient;
import com.init.kwave.chat.dto.*;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.recommendation.service.RecommendationService;
import com.init.kwave.search.dto.SearchResultResponse;
import com.init.kwave.search.service.SearchService;
import com.init.kwave.song.service.SongService;
import com.init.kwave.video.service.VideoService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
public class ChatService {
    private final SearchService searchService;
    private final RecommendationService recommendations;
    private final VideoService videos;
    private final ArtistService artists;
    private final SongService songs;
    private final OpenAiChatClient llm;

    public ChatResponse chat(ChatRequest request) {
        if (request == null || request.message() == null || request.message().isBlank() || request.message().length() > 800)
            throw new IllegalArgumentException("Message must contain 1 to 800 characters.");
        String message = request.message().trim();
        String language = Set.of("en", "zh", "ja").contains(Objects.toString(request.language(), "")) ? request.language() : "en";
        List<ChatTurnRequest> history = request.history() == null ? List.of() : request.history().stream()
                .filter(turn -> turn != null && ("user".equals(turn.role()) || "assistant".equals(turn.role())) && turn.content() != null)
                .skip(Math.max(0, request.history().size() - 6)).limit(6)
                .map(turn -> new ChatTurnRequest(turn.role(), turn.content().substring(0, Math.min(800, turn.content().length())))).toList();
        String lower = message.toLowerCase(Locale.ROOT);
        boolean requiresWeb = ChatQueryPolicy.requiresWeb(message, history);
        List<String> categories = new ArrayList<>();
        if (has(lower, "movie", "film", "영화", "映画", "电影")) categories.add("movie");
        if (has(lower, "drama", "드라마", "ドラマ", "电视剧")) categories.add("drama");
        if (has(lower, "song", "music", "ost", "노래", "음악", "楽曲", "音楽", "歌曲", "音乐")) categories.add("song");
        if (has(lower, "idol", "artist", "group", "아이돌", "그룹", "アイドル", "アーティスト", "组合", "艺人")) categories.add("idol");
        List<String> tags = new ArrayList<>();
        if (has(lower, "romance", "romantic", "love", "로맨스", "사랑", "恋愛", "爱情")) tags.add("Romance");
        if (has(lower, "thriller", "suspense", "스릴러", "スリラー", "悬疑", "惊悚")) tags.add("Thriller");
        if (has(lower, "comedy", "funny", "코미디", "コメディ", "喜剧")) tags.add("Comedy");
        if (has(lower, "ost", "soundtrack", "사운드트랙", "サウンドトラック", "原声")) tags.add("OST");
        if (has(lower, "group", "그룹", "グループ", "组合")) tags.add("Group");
        if (has(lower, "solo", "솔로", "ソロ", "独唱")) tags.add("Solo");
        String query = message;
        Optional<JsonNode> intent = llm.interpret(message, history);
        if (intent.isPresent()) {
            JsonNode plan = intent.get();
            query = plan.path("query").asText("").strip();
            if (query.length() > 120) query = query.substring(0, 120);
            List<String> parsed = strings(plan.path("categories")).stream().filter(Set.of("movie", "drama", "song", "idol")::contains).toList();
            if (!parsed.isEmpty()) categories = new ArrayList<>(parsed);
            List<String> parsedTags = strings(plan.path("tags"));
            if (!parsedTags.isEmpty()) tags = new ArrayList<>(parsedTags);
        }
        if (categories.isEmpty()) categories.addAll(List.of("movie", "drama", "song", "idol"));
        LinkedHashMap<String, RecommendationResponse> matches = new LinkedHashMap<>();
        Map<String, Object> details = new LinkedHashMap<>();
        if (request.context() != null) addContext(request.context(), language, matches, details);
        if (!query.isBlank()) {
            addSearch(query, language, matches);
            // Without an LLM, bounded title tokens still resolve names embedded in a sentence.
            if (matches.isEmpty() && intent.isEmpty()) {
                Arrays.stream(message.split("[^\\p{L}\\p{N}]+"))
                        .filter(word -> word.length() >= 3 && !STOP_WORDS.contains(word.toLowerCase(Locale.ROOT)))
                        .distinct().limit(5).forEach(word -> addSearch(word, language, matches));
            }
        }
        if (!tags.isEmpty() || has(lower, "recommend", "watch", "추천", "おすすめ", "推荐")) {
            for (RecommendationResponse item : recommendations.recommend(categories, tags, 6)) matches.putIfAbsent(item.id(), item);
        }
        List<RecommendationResponse> results = matches.values().stream().limit(6).toList();
        for (RecommendationResponse item : results.stream().limit(3).toList()) {
            Object detail = switch (item.contentType()) {
                case "movie", "drama" -> videos.getVideo(item.contentId(), language);
                case "song" -> songs.getSong(item.domainId(), language);
                case "idol" -> artists.getArtist(item.domainId(), language);
                default -> Map.of();
            };
            if (detail != null) details.put(item.id(), detail);
        }
        Map<String, Object> evidence = Map.of("message", message, "history", history, "catalogResults", results, "details", details);
        Optional<OpenAiChatClient.Answer> answer = llm.answerWithSources(language, evidence, requiresWeb);
        if (answer.isPresent()) {
            var value = answer.get();
            return new ChatResponse(value.text(), requiresWeb ? List.of() : results,
                    value.citations().isEmpty() ? "llm" : "web", value.citations());
        }
        return new ChatResponse(requiresWeb ? ChatQueryPolicy.unavailable(language) : catalogAnswer(language, results),
                requiresWeb ? List.of() : results, "catalog");
    }

    private void addSearch(String query, String language, Map<String, RecommendationResponse> matches) {
        for (SearchResultResponse result : searchService.search(query, language, null, PageRequest.of(0, 4))) {
            String kind = switch (result.resultType()) { case "ARTIST" -> "idol"; case "SONG" -> "song"; default -> "DRAMA".equalsIgnoreCase(result.subtype()) ? "drama" : "movie"; };
            String prefix = switch (kind) { case "idol" -> "artist"; case "song" -> "song"; default -> "video"; };
            var item = new RecommendationResponse(prefix + "-" + result.domainId(), kind, result.domainId(), result.contentId(), result.title(), Objects.toString(result.subtitle(), ""), result.imageUrl(), List.of(), "", 1, List.of("Title match"));
            matches.putIfAbsent(item.id(), item);
        }
    }

    private void addContext(ChatContextRequest context, String language, Map<String, RecommendationResponse> matches, Map<String, Object> details) {
        String type = Objects.toString(context.contentType(), "");
        Integer id = context.domainId();
        if ("movie".equals(type) || "drama".equals(type)) {
            if (context.contentId() == null || context.contentId() <= 0) throw new IllegalArgumentException("A valid contentId is required.");
            var video = videos.getVideo(context.contentId(), language);
            details.put("video", video);
            var item = new RecommendationResponse("video-" + video.contentId(), video.type().toLowerCase(Locale.ROOT), video.contentId(), video.contentId(), video.title(), Objects.toString(video.director(), ""), video.posterUrl(), video.genres(), Objects.toString(video.description(), ""), 100, List.of("Current title"));
            matches.put(item.id(), item);
        } else if ("idol".equals(type)) {
            if (id == null || id <= 0) throw new IllegalArgumentException("A valid artistId is required.");
            var artist = artists.getArtist(id, language);
            details.put("artist", artist);
            details.put("members", Boolean.TRUE.equals(artist.isGroup()) ? artists.getMembers(id, language, true) : List.of());
            details.put("songs", artists.getSongs(id, language));
            var item = new RecommendationResponse("artist-" + id, "idol", id, artist.contentId(), artist.name(), "K-POP artist", artist.repImgUrl(), List.of(), "", 100, List.of("Current artist"));
            matches.put(item.id(), item);
        } else if ("song".equals(type)) {
            if (id == null || id <= 0) throw new IllegalArgumentException("A valid songId is required.");
            var song = songs.getSong(id, language);
            details.put("song", song);
            var item = new RecommendationResponse("song-" + id, "song", id, song.contentId(), song.title(), song.artistName(), song.albumImgUrl(), List.of(), "", 100, List.of("Current song"));
            matches.put(item.id(), item);
        } else throw new IllegalArgumentException("Unsupported content type.");
    }

    private static final Set<String> STOP_WORDS = Set.of("what", "which", "some", "about", "could", "please", "recommend", "show", "movie", "movies", "drama", "dramas", "love", "romance", "songs", "music", "artist", "group", "the", "can", "you", "tell", "and", "get");
    private static boolean has(String text, String... words) { return Arrays.stream(words).anyMatch(text::contains); }
    private static List<String> strings(JsonNode node) {
        List<String> result = new ArrayList<>();
        if (node.isArray()) for (JsonNode value : node) if (value.isTextual() && !value.asText().isBlank() && value.asText().length() <= 40 && result.size() < 8) result.add(value.asText());
        return result;
    }
    private static String catalogAnswer(String language, List<RecommendationResponse> results) {
        String titles = String.join(", ", results.stream().limit(3).map(RecommendationResponse::title).toList());
        return switch (language) {
            case "zh" -> results.isEmpty() ? "目录中没有找到相关内容。请尝试作品名、艺人名或类型。" : "目录搜索结果：" + titles + "。打开卡片查看详情。当前仅提供目录搜索，暂时无法生成详细回答。";
            case "ja" -> results.isEmpty() ? "該当する情報が見つかりません。作品名、アーティスト名、ジャンルでお試しください。" : "検索結果：" + titles + "。カードで詳細をご覧ください。現在はカタログ検索のみ利用できます。";
            default -> results.isEmpty() ? "No matching information was found. Try a title, artist, or genre." : "Catalog matches: " + titles + ". Open a card for details. Detailed conversational answers are currently unavailable.";
        };
    }
}

