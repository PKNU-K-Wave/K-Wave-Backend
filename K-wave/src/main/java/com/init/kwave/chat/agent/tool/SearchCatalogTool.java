package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.chat.agent.ChatTool;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.food.dto.FoodListFilter;
import com.init.kwave.food.dto.FoodResponse;
import com.init.kwave.food.service.FoodService;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.search.dto.SearchResultResponse;
import com.init.kwave.search.service.SearchService;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.service.SongService;
import com.init.kwave.video.dto.VideoListFilter;
import com.init.kwave.video.dto.VideoResponse;
import com.init.kwave.video.dto.VideoSummaryResponse;
import com.init.kwave.video.service.VideoService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.init.kwave.chat.agent.tool.AgentCards.row;
import static com.init.kwave.chat.agent.tool.ToolArgs.*;

/**
 * 작품·곡·아티스트·음식 찾기. 세 가지 방식
 * - query: 제목·이름 검색 (모든 언어 번역 제목 대상) → 상세 도구에 넘길 ID
 * - quote: 명대사로 작품 찾기
 * - 조건(type + 장르·연도·분위기·세대 등): 추천 목록 (인기순)
 */
@Order(1)
@Component
@RequiredArgsConstructor
class SearchCatalogTool implements ChatTool {

    static final int DEFAULT_LIMIT = 8;
    static final int MAX_LIMIT = 10;
    static final List<String> TYPES = List.of("video", "song", "artist", "food");
    static final List<String> VIDEO_TYPES = List.of("drama", "movie");
    static final List<String> SONG_GENRES = List.of("Dance", "Ballad", "Hip-Hop", "Rock", "R&B", "Indie");
    static final List<String> MOODS = List.of("intense", "happy", "calm", "romantic", "sad");

    private final SearchService searchService;
    private final VideoService videoService;
    private final SongService songService;
    private final ArtistService artistService;
    private final FoodService foodService;
    private final FamousLineIndex famousLines;

    @Override
    public String name() {
        return "search_catalog";
    }

    @Override
    public String description() {
        return "Find Korean dramas, movies, songs, K-pop artists or Korean foods in the K-Wave catalog. "
                + "Use 'query' for a title or a name in any language; results give ids for get_video, get_song, get_artist, get_recipes. "
                + "Use 'quote' to find which drama or movie a famous line is from. "
                + "Without query, set 'type' and filters to get popular recommendations. "
                + "For actors use find_actor; for what came out in a year use get_year; "
                + "for trendy words, snacks or products in Korea use get_trend.";
    }

    @Override
    public Map<String, Object> parameters() {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("query", string("Title or name to look up, as the user wrote it"));
        p.put("quote", string("A famous line (any language) to find the drama or movie it is from"));
        p.put("type", enumOf("What to search or recommend", TYPES));
        p.put("videoType", enumOf("Only dramas or only movies", VIDEO_TYPES));
        p.put("genre", string("Video genre in English, e.g. ROMANCE, COMEDY, HORROR, THRILLER, ACTION, FANTASY, CRIME, FAMILY"));
        p.put("year", integer("Release year"));
        p.put("hasOst", bool("Only videos with an OST, or only OST songs"));
        p.put("songGenre", enumOf("Song genre", SONG_GENRES));
        p.put("mood", enumOf("Song mood", MOODS));
        p.put("generation", integer("K-pop generation 1-5"));
        p.put("isGroup", bool("true for groups, false for solo artists"));
        p.put("spicy", bool("Only spicy foods"));
        p.put("vegetarian", bool("Only vegetarian foods"));
        p.put("limit", integer("Max results, default 8, up to 10"));
        return object(p);
    }

    @Override
    public ToolResult execute(JsonNode args, String language) {
        int limit = Math.max(1, Math.min(MAX_LIMIT, optionalInt(args, "limit") == null ? DEFAULT_LIMIT : optionalInt(args, "limit")));
        String quote = optionalText(args, "quote");
        if (quote != null) {
            return byQuote(quote, language);
        }
        String query = optionalText(args, "query");
        String type = optionalEnum(args, "type", TYPES);
        if (query != null) {
            return byName(query, type, limit, language);
        }
        String kind = type != null ? type : guessType(args);
        return switch (kind) {
            case "song" -> songs(args, limit, language);
            case "artist" -> artists(args, limit, language);
            case "food" -> foods(args, limit, language);
            default -> videos(args, limit, language);
        };
    }

    private ToolResult byQuote(String quote, String language) {
        List<Map<String, Object>> rows = new ArrayList<>();
        List<RecommendationResponse> cards = new ArrayList<>();
        for (FamousLineIndex.Match match : famousLines.search(quote, 3)) {
            VideoResponse video = videoService.getVideo(match.contentId(), language);
            String line = video.famousLines() == null ? null : video.famousLines().stream()
                    .filter(l -> match.lineId().equals(l.lineId())).map(l -> AgentCards.clip(l.lineText(), 160)).findFirst().orElse(null);
            rows.add(row("videoId", video.contentId(), "title", video.title(), "type", lower(video.type()),
                    "year", AgentCards.year(video.releaseDate()), "line", line, "match", Math.round(match.score() * 100) + "%"));
            cards.add(AgentCards.video(video.contentId(), video.type(), video.title(), video.director(), video.posterUrl(),
                    video.genres(), video.description()));
        }
        return ToolResult.of(Map.of("results", rows), cards);
    }

    private ToolResult byName(String query, String type, int limit, String language) {
        List<SearchResultResponse> found = searchService.search(query, language,
                type == null ? null : type.toUpperCase(Locale.ROOT), PageRequest.of(0, limit)).getContent();
        List<Map<String, Object>> rows = found.stream().map(r -> row(
                "kind", AgentCards.kind(r), "id", AgentCards.id(r), "title", r.title(), "subtitle", r.subtitle(),
                "videoType", "VIDEO".equals(r.resultType()) ? lower(r.subtype()) : null)).toList();
        return ToolResult.of(Map.of("results", rows), found.stream().map(AgentCards::search).toList());
    }

    private ToolResult videos(JsonNode args, int limit, String language) {
        String videoType = optionalEnum(args, "videoType", VIDEO_TYPES);
        String genre = optionalText(args, "genre");
        Integer year = optionalInt(args, "year");
        VideoListFilter filter = new VideoListFilter(videoType == null ? null : videoType.toUpperCase(Locale.ROOT),
                genre == null ? null : List.of(genre), year, year, null, optionalBool(args, "hasOst"), null);
        List<VideoSummaryResponse> found = videoService.getVideos(filter, language,
                PageRequest.of(0, limit, Sort.by(Sort.Order.desc("voteCount"), Sort.Order.asc("contentId")))).getContent();
        List<Map<String, Object>> rows = found.stream().map(v -> row("videoId", v.contentId(), "title", v.title(),
                "type", lower(v.type()), "year", AgentCards.year(v.releaseDate()), "genres", AgentCards.first(v.genres(), 3))).toList();
        List<RecommendationResponse> cards = found.stream().map(v -> AgentCards.video(v.contentId(), v.type(), v.title(),
                v.director(), v.posterUrl(), v.genres(), v.description())).toList();
        return ToolResult.of(Map.of("results", rows), cards);
    }

    private ToolResult songs(JsonNode args, int limit, String language) {
        Boolean ost = optionalBool(args, "hasOst");
        List<SongResponse> found = songService.getChatSongs(PageRequest.of(0, limit), optionalEnum(args, "songGenre", SONG_GENRES),
                optionalEnum(args, "mood", MOODS), Boolean.TRUE.equals(ost), List.of(), optionalInt(args, "year"), language).getContent();
        List<Map<String, Object>> rows = found.stream().map(s -> row("songId", s.songId(), "title", s.title(),
                "artist", s.artistName(), "artistId", s.artistId(), "year", AgentCards.year(s.releaseDate()),
                "genre", s.genreMain(), "mood", s.moodMain())).toList();
        return ToolResult.of(Map.of("results", rows), found.stream().map(AgentCards::song).toList());
    }

    private ToolResult artists(JsonNode args, int limit, String language) {
        Integer generation = optionalInt(args, "generation");
        if (generation != null && (generation < 1 || generation > 5)) {
            throw new IllegalArgumentException("generation must be 1-5");
        }
        Boolean group = optionalBool(args, "isGroup");
        List<ArtistResponse> pool = generation != null
                ? artistService.getPopularArtistsOfGeneration(generation + "세대", 40, language).getContent()
                : artistService.getArtists(PageRequest.of(0, 40), language).getContent();
        List<ArtistResponse> found = pool.stream().filter(a -> group == null || group.equals(a.isGroup())).limit(limit).toList();
        List<Map<String, Object>> rows = found.stream().map(a -> row("artistId", a.artistId(), "name", a.name(),
                "group", a.isGroup(), "generation", a.generationName(), "debutYear", a.debutYear(), "agency", a.agency())).toList();
        return ToolResult.of(Map.of("results", rows), found.stream().map(AgentCards::artist).toList());
    }

    private ToolResult foods(JsonNode args, int limit, String language) {
        boolean vegetarian = Boolean.TRUE.equals(optionalBool(args, "vegetarian"));
        boolean spicy = Boolean.TRUE.equals(optionalBool(args, "spicy"));
        List<FoodResponse> found = foodService.getFoods(PageRequest.of(0, 60), new FoodListFilter(null, vegetarian, Set.of()), language)
                .getContent().stream()
                .filter(f -> !spicy || f.spiceLevel() != null && f.spiceLevel() >= 2)
                .limit(limit).toList();
        List<Map<String, Object>> rows = found.stream().map(f -> row("foodId", f.foodId(), "name", f.name(),
                "category", f.categoryName(), "spiceLevel", f.spiceLevel(), "vegetarian", f.isVegetarian())).toList();
        List<RecommendationResponse> cards = found.stream().map(f -> AgentCards.food(f.foodId(), f.foodId(), f.name(),
                f.categoryName(), f.imageUrl(), "")).toList();
        return ToolResult.of(Map.of("results", rows), cards);
    }

    // type 이 없으면 넣은 조건으로 짐작한다
    private static String guessType(JsonNode args) {
        if (args.hasNonNull("songGenre") || args.hasNonNull("mood")) return "song";
        if (args.hasNonNull("generation") || args.hasNonNull("isGroup")) return "artist";
        if (args.hasNonNull("spicy") || args.hasNonNull("vegetarian")) return "food";
        return "video";
    }

    private static String lower(String value) {
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }
}
