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
import com.init.kwave.song.dto.OstVideoResponse;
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
import java.util.Collections;
import java.util.Comparator;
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
 * - 조건(type + 장르·연도·분위기·세대 등): 추천 목록
 *   영상은 요청 장르에 맞는 정도 × 인기로 정렬 (#157). 조건 없는 추천은 인기 상위 안에서 섞어 매번 다르게
 *   음식은 분류·재료 빼기·맵기·채식 조건을 DB 에서 걸고, 인기(위키백과 언어 수) 상위 안에서 섞는다 (#166)
 */
@Order(1)
@Component
@RequiredArgsConstructor
class SearchCatalogTool implements ChatTool {

    static final int DEFAULT_LIMIT = 8;
    static final int MAX_LIMIT = 10;
    // 영상 추천은 모델이 질문에 맞는 작품을 고를 수 있게 후보를 더 준다
    static final int VIDEO_LIMIT = 15;
    // 장르 추천: 인기 상위 이만큼 안에서 장르 맞는 정도로 다시 줄 세운다 (너무 안 알려진 작품이 앞에 오지 않게)
    static final int FIT_POOL = 60;
    // 장르를 여러 개 다 가진 작품을 찾을 때 DB 에서 먼저 가져오는 수 (DB 조건은 '하나라도 가진')
    static final int MULTI_GENRE_POOL = 300;
    // 조건 없는 추천: 인기 상위 이만큼 안에서 섞는다
    static final int SHUFFLE_POOL = 30;
    static final List<String> GENRES = List.of("ACTION", "ADVENTURE", "ANIMATION", "COMEDY", "CRIME", "DAILY_DRAMA",
            "DOCUMENTARY", "DRAMA", "FAMILY", "FANTASY", "HISTORY", "HORROR", "KIDS", "MUSIC", "MYSTERY", "POLITICS",
            "ROMANCE", "SF", "THRILLER", "WAR", "WESTERN");
    static final List<String> TYPES = List.of("video", "song", "artist", "food");
    static final List<String> VIDEO_TYPES = List.of("drama", "movie");
    static final List<String> SONG_GENRES = List.of("Dance", "Ballad", "Hip-Hop", "Rock", "R&B", "Indie");
    static final List<String> MOODS = List.of("intense", "happy", "calm", "romantic", "sad");
    static final List<String> FOOD_CATEGORIES = List.of("GRILL", "SIDE", "SOUP", "RICE", "NOODLE", "STREET", "STEW",
            "RICE_CAKE", "DRINK", "DESSERT");
    static final List<String> INGREDIENTS = List.of("PORK", "BEEF", "SEAFOOD");
    // 음식 추천: 조건에 맞는 음식 중 인기 상위 limit 의 이 배수 안에서 섞는다 (유명한 음식이 먼저, 매번 같은 결과는 아니게, #166)
    static final int FOOD_POOL_FACTOR = 2;

    private final SearchService searchService;
    private final VideoService videoService;
    private final SongService songService;
    private final ArtistService artistService;
    private final FoodService foodService;
    private final FamousLineIndex famousLines;
    // 조건 없는 추천을 섞을 때 쓴다 (테스트에서 고정 값으로 바꿈)
    java.util.Random random = new java.util.Random();

    @Override
    public String name() {
        return "search_catalog";
    }

    @Override
    public String description() {
        return "Find Korean dramas, movies, songs, K-pop artists or Korean foods in the K-Wave catalog. "
                + "Use 'query' for a title or a name in any language; results give ids for get_video, get_song, get_artist, get_recipes. "
                + "Use 'quote' to find which drama or movie a famous line is from. "
                + "Without query, set 'type' and filters to get recommendations; "
                + "turn the user's wish into genres and excludeGenres (feel-good or light: COMEDY or FAMILY excluding THRILLER, HORROR, CRIME; "
                + "scary: HORROR, or MYSTERY for dramas; exciting: ACTION or THRILLER). "
                + "Video results are ordered by how well their genres fit, then popularity: recommend the ones that fit the request best, not just the first ones. "
                + "If the user also wants the OSTs of recommended videos, set hasOst so every result has an OST. "
                + "For songs similar to a given song, use find_similar_songs; for dramas or movies similar to a given title, use find_similar_videos. "
                + "for an era use yearFrom/yearTo (the 2000s: 2000-2009, older ones: yearTo=2012, recent ones: yearFrom=2020). "
                + "For actors use find_actor; for what came out in a year use get_year; "
                + "for trendy words, snacks or products in Korea use get_trend. "
                + "Foods are ordered by how well known they are abroad. For what the user cannot eat (diet, religion, allergy) "
                + "set excludeIngredients; only pork, beef and seafood are recorded, so never call a food halal or free of other allergens.";
    }

    @Override
    public Map<String, Object> parameters() {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("query", string("Title or name to look up, as the user wrote it"));
        p.put("quote", string("A famous line (any language) to find the drama or movie it is from"));
        p.put("type", enumOf("What to search or recommend", TYPES));
        p.put("videoType", enumOf("Only dramas or only movies", VIDEO_TYPES));
        p.put("genres", enumArray("Video genres; results have all of them. Dramas rarely have ROMANCE or THRILLER: "
                + "use COMEDY for romantic comedies and MYSTERY or CRIME for thrilling dramas", GENRES));
        p.put("excludeGenres", enumArray("Leave out videos with any of these genres", GENRES));
        p.put("year", integer("Release year (one year)"));
        p.put("yearFrom", integer("Released in or after this year, e.g. 2020 for recent ones"));
        p.put("yearTo", integer("Released in or before this year, e.g. 2009 for older ones (2000s and earlier)"));
        p.put("hasOst", bool("Only videos with an OST (set it when the user also asks for OSTs), or only OST songs"));
        p.put("songGenre", enumOf("Song genre", SONG_GENRES));
        p.put("mood", enumOf("Song mood", MOODS));
        p.put("generation", integer("K-pop generation 1-5"));
        p.put("isGroup", bool("true for groups, false for solo artists"));
        p.put("spicy", bool("Only spicy foods"));
        p.put("mild", bool("Only foods that are not spicy at all"));
        p.put("vegetarian", bool("Only vegetarian foods"));
        p.put("foodCategory", enumOf("Food category (soups and stews: SOUP or STEW)", FOOD_CATEGORIES));
        p.put("excludeIngredients", enumArray("Leave out foods with any of these ingredients", INGREDIENTS));
        p.put("limit", integer("Max results, default 8 (videos 15), up to 10 (videos 15)"));
        return object(p);
    }

    @Override
    public ToolResult execute(JsonNode args, String language) {
        Integer asked = optionalInt(args, "limit");
        String quote = optionalText(args, "quote");
        if (quote != null) {
            return byQuote(quote, language);
        }
        String query = optionalText(args, "query");
        String type = optionalEnum(args, "type", TYPES);
        if (query != null) {
            return byName(query, type, limit(asked, DEFAULT_LIMIT, MAX_LIMIT), language);
        }
        String kind = type != null ? type : guessType(args);
        int limit = "video".equals(kind) ? limit(asked, VIDEO_LIMIT, VIDEO_LIMIT) : limit(asked, DEFAULT_LIMIT, MAX_LIMIT);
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
        List<String> genres = requestedGenres(args);
        List<String> excluded = optionalEnumList(args, "excludeGenres", GENRES);
        Integer[] years = yearRange(args);
        Boolean ost = optionalBool(args, "hasOst");
        boolean noCondition = genres.isEmpty() && excluded.isEmpty() && years[0] == null && years[1] == null && ost == null;
        int pool = genres.size() > 1 ? MULTI_GENRE_POOL : !genres.isEmpty() ? FIT_POOL : noCondition ? SHUFFLE_POOL : limit;
        VideoListFilter filter = new VideoListFilter(videoType == null ? null : videoType.toUpperCase(Locale.ROOT),
                genres, years[0], years[1], null, ost, excluded);
        List<VideoSummaryResponse> found = new ArrayList<>(videoService.getVideos(filter, language,
                PageRequest.of(0, pool, Sort.by(Sort.Order.desc("voteCount"), Sort.Order.asc("contentId")))).getContent());
        if (!genres.isEmpty()) {
            // 인기순으로 온 목록에서 요청 장르를 모두 가진 작품만, 인기 상위 FIT_POOL 안에서 맞는 정도로 다시 줄 세운다
            found = found.stream().filter(v -> codes(v).containsAll(genres)).limit(FIT_POOL)
                    .sorted(Comparator.comparingDouble((VideoSummaryResponse v) -> -fitScore(genres, codes(v), v.voteCount())))
                    .toList();
        } else if (noCondition) {
            found = shuffled(found, limit);
        }
        found = found.stream().limit(limit).toList();
        List<Map<String, Object>> rows = found.stream().map(v -> row("videoId", v.contentId(), "title", v.title(),
                "type", lower(v.type()), "year", AgentCards.year(v.releaseDate()), "genres", AgentCards.first(v.genres(), 4))).toList();
        List<RecommendationResponse> cards = found.stream().map(v -> AgentCards.video(v.contentId(), v.type(), v.title(),
                v.director(), v.posterUrl(), v.genres(), v.description())).toList();
        return ToolResult.of(Map.of("results", rows), cards);
    }

    /**
     * 장르 맞는 정도 × 인기. 맞는 정도 = 작품 장르 중 요청 장르 비율 (코미디만 있는 작품 1, 코미디·스릴러면 1/2).
     * DRAMA 는 영화 대부분에 붙는 넓은 장르라 요청하지 않았으면 세지 않는다.
     * 인기는 평가 수 로그 (기생충 20,501 과 코미디 2위 1,132 의 18배 차이가 맞는 정도를 덮지 않게)
     */
    static double fitScore(List<String> requested, List<String> videoGenres, Integer voteCount) {
        List<String> counted = requested.contains("DRAMA") ? videoGenres
                : videoGenres.stream().filter(g -> !"DRAMA".equals(g)).toList();
        long matched = counted.stream().filter(requested::contains).count();
        double fit = counted.isEmpty() ? 0 : (double) matched / counted.size();
        return fit * Math.log10((voteCount == null ? 0 : voteCount) + 10);
    }

    private static List<String> codes(VideoSummaryResponse video) {
        return video.genreCodes() == null ? List.of() : video.genreCodes();
    }

    // genres 와 예전 이름 genre (한 개, 글자) 를 합친다
    private static List<String> requestedGenres(JsonNode args) {
        List<String> genres = new ArrayList<>(optionalEnumList(args, "genres", GENRES));
        String single = optionalText(args, "genre");
        if (single != null) {
            String code = single.strip().toUpperCase(Locale.ROOT).replace(' ', '_');
            code = List.of("SCI-FI", "SCIFI", "SCIENCE_FICTION").contains(code) ? "SF" : code;
            if (!GENRES.contains(code)) {
                throw new IllegalArgumentException("genre must be one of " + GENRES);
            }
            if (!genres.contains(code)) {
                genres.add(code);
            }
        }
        return genres;
    }

    private static int limit(Integer asked, int defaultLimit, int max) {
        return Math.max(1, Math.min(max, asked == null ? defaultLimit : asked));
    }

    private ToolResult songs(JsonNode args, int limit, String language) {
        Boolean ost = optionalBool(args, "hasOst");
        // 인기순(Last.fm 청취자 수, 없는 곡은 뒤로). 정렬이 없으면 곡 번호 순이라 오래된 앨범의 대화 트랙 같은 곡이 먼저 나온다
        Integer[] years = yearRange(args);
        // 곡인데 영상 장르 칸(genre)에 Dance·Ballad 를 넣는 경우가 있어 곡 장르로 받아 준다
        String songGenre = optionalEnum(args, "songGenre", SONG_GENRES);
        if (songGenre == null && args.hasNonNull("genre")) {
            String genre = args.get("genre").asText();
            songGenre = SONG_GENRES.stream().filter(g -> g.equalsIgnoreCase(genre)).findFirst().orElse(null);
        }
        String mood = optionalEnum(args, "mood", MOODS);
        boolean noCondition = songGenre == null && mood == null && ost == null && years[0] == null && years[1] == null;
        List<SongResponse> found = songService.getSongsInYears(noCondition ? SHUFFLE_POOL : limit, songGenre,
                mood, Boolean.TRUE.equals(ost), years[0], years[1], language).getContent();
        if (noCondition) {
            found = shuffled(found, limit);
        }
        // OST 면 어느 작품의 OST 인지 (한 번에 조회). 없으면 모델이 "다른 드라마" 같은 조건을 확인할 수 없다 (#165)
        Map<Integer, List<OstVideoResponse>> osts = songService.getOstVideosOfSongs(found.stream().map(SongResponse::contentId).toList(), language);
        List<Map<String, Object>> rows = found.stream().map(s -> row("songId", s.songId(), "title", s.title(),
                "artist", s.artistName(), "artistId", s.artistId(), "year", AgentCards.year(s.releaseDate()),
                "genre", s.genreMain(), "mood", s.moodMain(),
                "ostOf", AgentCards.first(osts.get(s.contentId()), 2).stream()
                        .map(v -> row("videoId", v.contentId(), "title", v.title())).toList())).toList();
        return ToolResult.of(Map.of("results", rows), found.stream().map(AgentCards::song).toList());
    }

    private ToolResult artists(JsonNode args, int limit, String language) {
        Integer generation = optionalInt(args, "generation");
        if (generation != null && (generation < 1 || generation > 5)) {
            throw new IllegalArgumentException("generation must be 1-5");
        }
        Boolean group = optionalBool(args, "isGroup");
        // 세대 조건이 없으면 전체 인기순 (예전엔 아티스트 번호 순이었음)
        List<ArtistResponse> pool = generation != null
                ? artistService.getPopularArtistsOfGeneration(generation + "세대", 40, language).getContent()
                : artistService.getArtists(PageRequest.of(0, 40, Sort.by(Sort.Order.desc("lastfmListeners"))), language).getContent();
        List<ArtistResponse> matched = pool.stream().filter(a -> group == null || group.equals(a.isGroup())).toList();
        List<ArtistResponse> found = generation == null && group == null
                ? shuffled(matched.stream().limit(SHUFFLE_POOL).toList(), limit)
                : matched.stream().limit(limit).toList();
        List<Map<String, Object>> rows = found.stream().map(a -> row("artistId", a.artistId(), "name", a.name(),
                "group", a.isGroup(), "generation", a.generationName(), "debutYear", a.debutYear(), "agency", a.agency())).toList();
        return ToolResult.of(Map.of("results", rows), found.stream().map(AgentCards::artist).toList());
    }

    private ToolResult foods(JsonNode args, int limit, String language) {
        boolean vegetarian = Boolean.TRUE.equals(optionalBool(args, "vegetarian"));
        boolean spicy = Boolean.TRUE.equals(optionalBool(args, "spicy"));
        boolean mild = Boolean.TRUE.equals(optionalBool(args, "mild"));
        if (spicy && mild) {
            throw new IllegalArgumentException("spicy and mild cannot both be true");
        }
        String category = optionalEnum(args, "foodCategory", FOOD_CATEGORIES);
        List<String> excluded = optionalEnumList(args, "excludeIngredients", INGREDIENTS);
        // 조건은 모두 DB 에서 건다 (예전엔 앞 60개만 가져와 맵기를 걸러 매운 음식 38개 중 일부만 후보였음).
        // 매운 음식은 맵기 2 이상, 안 매운 음식은 맵기 0 만 (맵기 정보가 없으면 모르니 뺀다)
        FoodListFilter filter = new FoodListFilter(category, vegetarian, Set.copyOf(excluded), spicy ? 2 : null, mild ? 0 : null);
        // 인기순 = 위키백과 언어 수 (웹 음식 목록 인기순과 같은 기준)
        List<FoodResponse> pool = foodService.getFoods(PageRequest.of(0, limit * FOOD_POOL_FACTOR,
                Sort.by(Sort.Order.desc("wikipediaLanguages"), Sort.Order.asc("contentId"))), filter, language).getContent();
        List<FoodResponse> found = shuffled(pool, limit);
        List<Map<String, Object>> rows = found.stream().map(f -> row("foodId", f.foodId(), "name", f.name(),
                "category", f.categoryName(), "spiceLevel", f.spiceLevel(), "vegetarian", f.isVegetarian(),
                "pork", f.containsPork(), "beef", f.containsBeef(), "seafood", f.containsSeafood())).toList();
        List<RecommendationResponse> cards = found.stream().map(f -> AgentCards.food(f.foodId(), f.foodId(), f.name(),
                f.categoryName(), f.imageUrl(), "")).toList();
        return ToolResult.of(Map.of("results", rows), cards);
    }

    // 인기 상위 후보를 섞어 앞에서 limit 개
    private <T> List<T> shuffled(List<T> candidates, int limit) {
        List<T> copy = new ArrayList<>(candidates);
        Collections.shuffle(copy, random);
        return copy.stream().limit(limit).toList();
    }

    // year 하나면 그해만, yearFrom·yearTo 가 있으면 범위 ("옛날 노래" → yearTo=2009 등)
    private static Integer[] yearRange(JsonNode args) {
        Integer year = optionalInt(args, "year");
        Integer from = optionalInt(args, "yearFrom");
        Integer to = optionalInt(args, "yearTo");
        Integer[] range = {from != null ? from : year, to != null ? to : year};
        if (range[0] != null && range[1] != null && range[0] > range[1]) {
            throw new IllegalArgumentException("yearFrom must not be after yearTo");
        }
        return range;
    }

    // type 이 없으면 넣은 조건으로 짐작한다
    private static String guessType(JsonNode args) {
        if (args.hasNonNull("songGenre") || args.hasNonNull("mood")) return "song";
        if (args.hasNonNull("generation") || args.hasNonNull("isGroup")) return "artist";
        if (args.hasNonNull("spicy") || args.hasNonNull("mild") || args.hasNonNull("vegetarian")
                || args.hasNonNull("foodCategory") || args.hasNonNull("excludeIngredients")) return "food";
        return "video";
    }

    private static String lower(String value) {
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }
}
