package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.chat.agent.ChatTool;
import com.init.kwave.chat.agent.ChatToolRegistry;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.food.dto.FoodListFilter;
import com.init.kwave.food.dto.FoodResponse;
import com.init.kwave.food.service.FoodService;
import com.init.kwave.food.service.RecipeService;
import com.init.kwave.foodscene.service.FoodSceneService;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.search.dto.SearchResultResponse;
import com.init.kwave.search.service.SearchService;
import com.init.kwave.song.dto.OstVideoResponse;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.service.SongService;
import com.init.kwave.timeline.service.TimelineService;
import com.init.kwave.trend.service.TrendService;
import com.init.kwave.video.dto.FamousLineResponse;
import com.init.kwave.video.dto.FilmographyItemResponse;
import com.init.kwave.video.dto.VideoListFilter;
import com.init.kwave.video.dto.VideoResponse;
import com.init.kwave.video.dto.VideoSummaryResponse;
import com.init.kwave.video.entity.FamousLine;
import com.init.kwave.video.entity.FamousLineTranslation;
import com.init.kwave.video.repository.FamousLineRepository;
import com.init.kwave.video.repository.FamousLineTranslationRepository;
import com.init.kwave.video.repository.VideoSimilarRepository;
import com.init.kwave.video.service.ActorService;
import com.init.kwave.video.service.VideoService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentToolsTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final SearchService searchService = mock(SearchService.class);
    private final VideoService videoService = mock(VideoService.class);
    private final SongService songService = mock(SongService.class);
    private final ArtistService artistService = mock(ArtistService.class);
    private final FoodService foodService = mock(FoodService.class);
    private final FamousLineRepository lineRepository = mock(FamousLineRepository.class);
    private final FamousLineTranslationRepository lineTranslations = mock(FamousLineTranslationRepository.class);
    private final FamousLineIndex famousLines = new FamousLineIndex(lineRepository, lineTranslations);
    private final SearchCatalogTool search = new SearchCatalogTool(searchService, videoService, songService, artistService,
            foodService, famousLines);

    @Test
    void 도구_이름은_평가_세트의_도구_이름과_같다() {
        ChatToolRegistry registry = new ChatToolRegistry(List.of(search, new GetVideoTool(videoService),
                new FindActorTool(mock(ActorService.class)), new ActorWorksTool(mock(ActorService.class)),
                new GetArtistTool(artistService), new GetSongTool(songService, videoService, mock(ContentRelationRepository.class)),
                new FoodScenesTool(mock(FoodSceneService.class)), new RecipesTool(foodService, mock(RecipeService.class)),
                new YearTool(mock(TimelineService.class)), new TrendTool(mock(TrendService.class)),
                new FindSimilarSongsTool(songService, mock(SongSimilarityIndex.class)),
                new FindSimilarVideosTool(videoService, mock(VideoSimilarRepository.class))));

        assertThat(registry.declarations()).extracting(d -> d.get("name")).containsExactly(
                "search_catalog", "get_video", "find_actor", "get_actor_works", "get_artist", "get_song",
                "get_food_scenes", "get_recipes", "get_year", "get_trend", "find_similar_songs", "find_similar_videos");
    }

    @Test
    void 이름_검색은_종류를_대문자로_넘기고_ID_는_영상이면_contentId_나머지는_도메인_ID() {
        when(searchService.search(eq("Drawer"), eq("en"), eq("SONG"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                new SearchResultResponse("SONG", null, 13565, 9001, "Drawer", "10CM", null, null))));

        ToolResult result = search.execute(args(Map.of("query", "Drawer", "type", "song", "limit", 3)), "en");

        assertThat(result.summary().toString()).contains("kind=song", "id=13565", "title=Drawer");
        assertThat(result.cards()).extracting(RecommendationResponse::id).containsExactly("song-13565");
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(searchService).search(eq("Drawer"), eq("en"), eq("SONG"), page.capture());
        assertThat(page.getValue().getPageSize()).isEqualTo(3);
    }

    @Test
    void 명대사는_가장_비슷한_작품을_찾고_훨씬_덜_비슷한_작품은_뺀다() {
        FamousLine exact = line(1, 1532, "사과할까요? 고백할까요?");
        FamousLine other = line(2, 844, "용서를 받았다고 하더군요");
        when(lineRepository.findAll()).thenReturn(List.of(exact, other));
        FamousLineTranslation en = translation(1, "Should I apologize? Or should I confess?");
        FamousLineTranslation en2 = translation(2, "He said he was forgiven. Should I forgive?");
        when(lineTranslations.findAll()).thenReturn(List.of(en, en2));
        when(videoService.getVideo(1532, "en")).thenReturn(video(1532, "Descendants of the Sun",
                List.of(new FamousLineResponse(1, "Should I apologize? Or should I confess?"))));

        ToolResult result = search.execute(args(Map.of("quote", "should i apologize or should i confess")), "en");

        assertThat(result.cards()).extracting(RecommendationResponse::id).containsExactly("video-1532");
        assertThat(result.summary().toString()).contains("Descendants of the Sun", "match=100%");
    }

    @Test
    void 짧은_명대사는_찾지_않는다() {
        assertThat(famousLines.search("네", 3)).isEmpty();
    }

    @Test
    void 조건만_있으면_인기순_추천_영상은_장르와_연도를_걸어_찾는다() {
        when(videoService.getVideos(any(), eq("en"), any(Pageable.class))).thenReturn(Page.empty());

        search.execute(args(Map.of("videoType", "movie", "genre", "HORROR", "year", 2016, "hasOst", true)), "en");

        ArgumentCaptor<VideoListFilter> filter = ArgumentCaptor.forClass(VideoListFilter.class);
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(videoService).getVideos(filter.capture(), eq("en"), page.capture());
        assertThat(filter.getValue()).isEqualTo(new VideoListFilter("MOVIE", List.of("HORROR"), 2016, 2016, null, true, null));
        assertThat(page.getValue().getSort().getOrderFor("voteCount")).isNotNull();
    }

    @Test
    void 곡_조건은_인기순_곡_추천으로_가고_연도_범위도_넘긴다() {
        when(songService.getSongsInYears(8, "Ballad", "sad", false, null, null, "en"))
                .thenReturn(new PageImpl<>(List.of(song(7, "Spring Day"))));

        ToolResult result = search.execute(args(Map.of("songGenre", "Ballad", "mood", "sad")), "en");

        assertThat(result.cards()).extracting(RecommendationResponse::id).containsExactly("song-7");
        // "옛날 노래" → 2009년 이전
        when(songService.getSongsInYears(8, "Dance", null, false, null, 2009, "en")).thenReturn(new PageImpl<>(List.of()));
        search.execute(args(Map.of("songGenre", "Dance", "yearTo", 2009)), "en");
        verify(songService).getSongsInYears(8, "Dance", null, false, null, 2009, "en");
        // 곡인데 genre 칸에 곡 장르를 넣어도 곡 장르로 받는다
        when(songService.getSongsInYears(8, "Ballad", null, false, null, 2012, "en")).thenReturn(new PageImpl<>(List.of()));
        search.execute(args(Map.of("type", "song", "genre", "ballad", "yearTo", 2012)), "en");
        verify(songService).getSongsInYears(8, "Ballad", null, false, null, 2012, "en");
        assertThatThrownBy(() -> search.execute(args(Map.of("type", "song", "yearFrom", 2020, "yearTo", 2010)), "en"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 영상도_연도_범위로_찾는다() {
        when(videoService.getVideos(any(), eq("en"), any(Pageable.class))).thenReturn(Page.empty());

        search.execute(args(Map.of("videoType", "drama", "yearTo", 2009)), "en");

        ArgumentCaptor<VideoListFilter> filter = ArgumentCaptor.forClass(VideoListFilter.class);
        verify(videoService).getVideos(filter.capture(), eq("en"), any(Pageable.class));
        assertThat(filter.getValue().yearFrom()).isNull();
        assertThat(filter.getValue().yearTo()).isEqualTo(2009);
    }

    @Test
    void 세대와_그룹_조건은_그_세대_인기_아티스트에서_고른다() {
        when(artistService.getPopularArtistsOfGeneration(eq("4세대"), anyInt(), eq("en"))).thenReturn(new PageImpl<>(List.of(
                artist(49, "NewJeans", true), artist(70, "IU", false))));

        ToolResult result = search.execute(args(Map.of("generation", 4, "isGroup", true)), "en");

        assertThat(result.cards()).extracting(RecommendationResponse::id).containsExactly("artist-49");
        assertThatThrownBy(() -> search.execute(args(Map.of("generation", 9)), "en"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 매운_음식은_맵기_2_이상_안_매운_음식은_맵기_0_조건을_DB_에서_건다() {
        when(foodService.getFoods(any(), any(), eq("en"))).thenReturn(Page.empty());

        search.execute(args(Map.of("spicy", true)), "en");
        search.execute(args(Map.of("mild", true)), "en");

        ArgumentCaptor<FoodListFilter> filter = ArgumentCaptor.forClass(FoodListFilter.class);
        verify(foodService, org.mockito.Mockito.times(2)).getFoods(any(), filter.capture(), eq("en"));
        assertThat(filter.getAllValues()).containsExactly(
                new FoodListFilter(null, false, java.util.Set.of(), 2, null),
                new FoodListFilter(null, false, java.util.Set.of(), null, 0));
        assertThatThrownBy(() -> search.execute(args(Map.of("spicy", true, "mild", true)), "en"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 음식_분류와_빼는_재료를_넘기고_결과에_재료를_적는다() {
        when(foodService.getFoods(any(), any(), eq("en"))).thenReturn(new PageImpl<>(List.of(food(1, "Kimchi stew", 2))));

        // type 없이 음식 조건만 줘도 음식으로 찾는다
        ToolResult result = search.execute(args(Map.of("foodCategory", "STEW", "excludeIngredients", List.of("PORK", "SEAFOOD"))), "en");

        ArgumentCaptor<FoodListFilter> filter = ArgumentCaptor.forClass(FoodListFilter.class);
        verify(foodService).getFoods(any(), filter.capture(), eq("en"));
        assertThat(filter.getValue()).isEqualTo(new FoodListFilter("STEW", false, java.util.Set.of("PORK", "SEAFOOD"), null, null));
        assertThat(result.summary().toString()).contains("name=Kimchi stew", "pork=false, beef=false, seafood=false");
        assertThat(search.execute(args(Map.of("excludeIngredients", List.of("PORK"))), "en").cards()).hasSize(1);
        assertThatThrownBy(() -> search.execute(args(Map.of("foodCategory", "PIZZA")), "en")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> search.execute(args(Map.of("excludeIngredients", List.of("EGG"))), "en"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 음식은_인기순_상위_후보_안에서_섞는다() {
        List<FoodResponse> popular = IntStream.rangeClosed(1, 16).mapToObj(i -> food(i, "Food " + i, 1)).toList();
        when(foodService.getFoods(any(), any(), eq("en"))).thenReturn(new PageImpl<>(popular));
        search.random = new Random(7);

        ToolResult result = search.execute(args(Map.of("type", "food")), "en");

        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(foodService).getFoods(page.capture(), any(), eq("en"));
        // 기본 8개의 2배를 위키백과 언어 수 순으로 가져온다
        assertThat(page.getValue().getPageSize()).isEqualTo(SearchCatalogTool.DEFAULT_LIMIT * SearchCatalogTool.FOOD_POOL_FACTOR);
        assertThat(page.getValue().getSort().getOrderFor("wikipediaLanguages").isDescending()).isTrue();
        assertThat(result.cards()).hasSize(SearchCatalogTool.DEFAULT_LIMIT)
                .allMatch(card -> popular.stream().anyMatch(f -> ("food-" + f.foodId()).equals(card.id())));
        assertThat(result.cards()).extracting(RecommendationResponse::id)
                .isNotEqualTo(IntStream.rangeClosed(1, 8).mapToObj(i -> "food-" + i).toList());
    }

    @Test
    void 출연작은_드라마나_영화만_골라_15개까지() {
        ActorService actors = mock(ActorService.class);
        List<FilmographyItemResponse> works = java.util.stream.IntStream.range(0, 20)
                .mapToObj(i -> new FilmographyItemResponse(i, "T" + i, null, null, LocalDate.of(2020, 1, 1),
                        i % 2 == 0 ? "DRAMA" : "MOVIE", "role", "role", null, null, List.of(), List.of(), "en")).toList();
        when(actors.getFilmography(4, "en")).thenReturn(works);

        ToolResult result = new ActorWorksTool(actors).execute(args(Map.of("actorId", 4, "videoType", "drama")), "en");

        assertThat(result.cards()).hasSize(10).allMatch(c -> c.contentType().equals("drama"));
        assertThat(new ActorWorksTool(actors).execute(args(Map.of("actorId", 4)), "en").cards()).hasSize(15);
    }

    @Test
    void 곡_상세는_어느_작품의_OST_인지_알려준다() {
        ContentRelationRepository relations = mock(ContentRelationRepository.class);
        SongResponse drawer = song(13565, "Drawer");
        when(songService.getSong(13565, "en")).thenReturn(drawer);
        when(relations.findOstVideoContentIds(drawer.contentId())).thenReturn(List.of(1716));
        when(videoService.getVideo(1716, "en")).thenReturn(video(1716, "Our Beloved Summer", List.of()));

        ToolResult result = new GetSongTool(songService, videoService, relations).execute(args(Map.of("songId", 13565)), "en");

        assertThat(result.summary().toString()).contains("ostOf=[{videoId=1716, title=Our Beloved Summer");
        assertThat(result.cards()).extracting(RecommendationResponse::id).containsExactly("song-13565", "video-1716");
    }

    @Test
    void 곡_추천_결과에_어느_작품의_OST_인지_붙인다() {
        SongResponse drawer = song(13565, "Drawer");
        SongResponse other = song(7, "Spring Day");
        when(songService.getSongsInYears(8, null, "sad", true, null, null, "en")).thenReturn(new PageImpl<>(List.of(drawer, other)));
        when(songService.getOstVideosOfSongs(List.of(drawer.contentId(), other.contentId()), "en")).thenReturn(Map.of(
                drawer.contentId(), List.of(new OstVideoResponse(1716, "DRAMA", "Our Beloved Summer", 2021, null, null))));

        ToolResult result = search.execute(args(Map.of("type", "song", "mood", "sad", "hasOst", true)), "en");

        assertThat(result.summary().toString())
                .contains("title=Drawer, artist=10CM, artistId=81, year=2021, genre=Ballad, mood=sad, ostOf=[{videoId=1716, title=Our Beloved Summer}]")
                // OST 가 아닌 곡은 ostOf 칸이 없다
                .contains("title=Spring Day, artist=10CM, artistId=81, year=2021, genre=Ballad, mood=sad}");
    }

    @Test
    void 작품_속_음식은_videoId_나_foodId_가_있어야_한다() {
        ChatTool tool = new FoodScenesTool(mock(FoodSceneService.class));
        assertThatThrownBy(() -> tool.execute(args(Map.of()), "en")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 받는_값은_숫자_문자열도_받고_잘못된_값은_오류다() {
        assertThat(ToolArgs.optionalInt(args(Map.of("id", "42")), "id")).isEqualTo(42);
        assertThatThrownBy(() -> ToolArgs.optionalInt(args(Map.of("id", "forty")), "id")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ToolArgs.optionalEnum(args(Map.of("t", "show")), "t", List.of("drama", "movie")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(ToolArgs.optionalEnum(args(Map.of("t", "DRAMA")), "t", List.of("drama", "movie"))).isEqualTo("drama");
        assertThatThrownBy(() -> ToolArgs.requiredText(args(Map.of("q", "x".repeat(201))), "q")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 요약_한_줄은_빈_값을_빼서_토큰을_아낀다() {
        assertThat(AgentCards.row("a", 1, "b", null, "c", " ", "d", List.of(), "e", "x")).containsOnlyKeys("a", "e");
        assertThat(AgentCards.clip("가나다라마", 3)).isEqualTo("가나다…");
    }

    @Test
    void 장르_추천은_장르가_요청에_맞는_작품을_인기작보다_앞에_둔다() {
        // 기생충: 코미디·스릴러 (평가 20,501) / 7번방의 선물: 코미디만 (490) / 모럴센스: 코미디·로맨스 (310). DRAMA 는 세지 않음
        VideoSummaryResponse parasite = summary(541, "Parasite", 20501, "COMEDY", "DRAMA", "THRILLER");
        VideoSummaryResponse miracle = summary(600, "Miracle in Cell No.7", 490, "COMEDY", "DRAMA");
        VideoSummaryResponse moral = summary(700, "Love and Leashes", 310, "COMEDY", "ROMANCE");
        when(videoService.getVideos(any(), eq("en"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(parasite, miracle, moral)));

        ToolResult result = search.execute(args(Map.of("videoType", "movie", "genres", List.of("COMEDY"))), "en");

        assertThat(result.cards()).extracting(RecommendationResponse::title)
                .containsExactly("Miracle in Cell No.7", "Parasite", "Love and Leashes");
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(videoService).getVideos(any(), eq("en"), page.capture());
        assertThat(page.getValue().getPageSize()).isEqualTo(SearchCatalogTool.FIT_POOL);
    }

    @Test
    void 장르를_여러_개_주면_모두_가진_작품만_빼는_장르는_필터로_넘긴다() {
        VideoSummaryResponse parasite = summary(541, "Parasite", 20501, "COMEDY", "DRAMA", "THRILLER");
        VideoSummaryResponse moral = summary(700, "Love and Leashes", 310, "COMEDY", "ROMANCE");
        when(videoService.getVideos(any(), eq("en"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(parasite, moral)));

        ToolResult result = search.execute(args(Map.of("genres", List.of("comedy", "ROMANCE"),
                "excludeGenres", List.of("HORROR", "CRIME"))), "en");

        assertThat(result.cards()).extracting(RecommendationResponse::title).containsExactly("Love and Leashes");
        ArgumentCaptor<VideoListFilter> filter = ArgumentCaptor.forClass(VideoListFilter.class);
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(videoService).getVideos(filter.capture(), eq("en"), page.capture());
        assertThat(filter.getValue().genres()).containsExactly("COMEDY", "ROMANCE");
        assertThat(filter.getValue().excludeGenres()).containsExactly("HORROR", "CRIME");
        assertThat(page.getValue().getPageSize()).isEqualTo(SearchCatalogTool.MULTI_GENRE_POOL);
        assertThatThrownBy(() -> search.execute(args(Map.of("genres", List.of("ROMCOM"))), "en"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 장르_점수는_맞는_비율과_평가_수_로그를_곱한다() {
        assertThat(SearchCatalogTool.fitScore(List.of("COMEDY"), List.of("COMEDY", "DRAMA"), 490))
                .isGreaterThan(SearchCatalogTool.fitScore(List.of("COMEDY"), List.of("COMEDY", "DRAMA", "THRILLER"), 20501));
        // DRAMA 를 요청하면 DRAMA 도 센다
        assertThat(SearchCatalogTool.fitScore(List.of("DRAMA"), List.of("DRAMA"), 90)).isEqualTo(2.0);
        assertThat(SearchCatalogTool.fitScore(List.of("COMEDY"), List.of(), null)).isZero();
    }

    @Test
    void 조건_없는_영상_추천은_인기_상위_30편을_섞어_15편을_준다() {
        List<VideoSummaryResponse> popular = IntStream.rangeClosed(1, 30)
                .mapToObj(i -> summary(i, "Video " + i, 10000 - i, "DRAMA")).toList();
        when(videoService.getVideos(any(), eq("en"), any(Pageable.class))).thenReturn(new PageImpl<>(popular));
        search.random = new Random(7);

        ToolResult result = search.execute(args(Map.of("videoType", "movie")), "en");

        assertThat(result.cards()).hasSize(SearchCatalogTool.VIDEO_LIMIT);
        List<String> top15 = popular.stream().limit(15).map(VideoSummaryResponse::title).toList();
        assertThat(result.cards()).extracting(RecommendationResponse::title).isNotEqualTo(top15);
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(videoService).getVideos(any(), eq("en"), page.capture());
        assertThat(page.getValue().getPageSize()).isEqualTo(SearchCatalogTool.SHUFFLE_POOL);
    }

    @Test
    void 조건_없는_아티스트_추천은_인기순_상위에서_섞는다() {
        when(artistService.getArtists(any(Pageable.class), eq("en"))).thenReturn(new PageImpl<>(IntStream.rangeClosed(1, 30)
                .mapToObj(i -> artist(i, "Artist " + i, true)).toList()));
        search.random = new Random(7);

        ToolResult result = search.execute(args(Map.of("type", "artist")), "en");

        assertThat(result.cards()).hasSize(SearchCatalogTool.DEFAULT_LIMIT);
        assertThat(result.cards()).extracting(RecommendationResponse::id)
                .isNotEqualTo(IntStream.rangeClosed(1, 8).mapToObj(i -> "artist-" + i).toList());
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(artistService).getArtists(page.capture(), eq("en"));
        assertThat(page.getValue().getSort().getOrderFor("lastfmListeners")).isNotNull();
    }

    @Test
    void 조건_없는_곡_추천은_인기_상위_30곡을_섞는다() {
        when(songService.getSongsInYears(SearchCatalogTool.SHUFFLE_POOL, null, null, false, null, null, "en"))
                .thenReturn(new PageImpl<>(IntStream.rangeClosed(1, 30).mapToObj(i -> song(i, "Song " + i)).toList()));
        search.random = new Random(7);

        ToolResult result = search.execute(args(Map.of("type", "song")), "en");

        assertThat(result.cards()).hasSize(SearchCatalogTool.DEFAULT_LIMIT);
        assertThat(result.cards()).extracting(RecommendationResponse::id)
                .isNotEqualTo(IntStream.rangeClosed(1, 8).mapToObj(i -> "song-" + i).toList());
    }

    private JsonNode args(Map<String, Object> values) {
        return mapper.valueToTree(values);
    }

    private static FamousLine line(int lineId, int contentId, String text) {
        FamousLine line = mock(FamousLine.class);
        when(line.getLineId()).thenReturn(lineId);
        when(line.getContentId()).thenReturn(contentId);
        when(line.getLineText()).thenReturn(text);
        return line;
    }

    private static FamousLineTranslation translation(int lineId, String text) {
        FamousLineTranslation t = mock(FamousLineTranslation.class);
        when(t.getLineId()).thenReturn(lineId);
        when(t.getLineText()).thenReturn(text);
        return t;
    }

    private static VideoResponse video(int contentId, String title, List<FamousLineResponse> lines) {
        return new VideoResponse(contentId, "DRAMA", title, "plot", "en", null, LocalDate.of(2016, 2, 24), null, null,
                "director", null, null, null, null, null, List.of(), List.of(), List.of(), List.of(), lines, List.of(), 0,
                List.of(), 0, List.of(), List.of(), null, List.of());
    }

    private static VideoSummaryResponse summary(int contentId, String title, int votes, String... genreCodes) {
        return new VideoSummaryResponse(contentId, "MOVIE", title, "plot", null, "en", LocalDate.of(2019, 5, 30), null, votes,
                "director", null, null, null, List.of(genreCodes), List.of(genreCodes), List.of(), 0, 0);
    }

    private static SongResponse song(int songId, String title) {
        return new SongResponse(songId, songId + 100000, title, "en", null, LocalDate.of(2021, 12, 1), null, 81, "10CM",
                null, null, "Ballad", null, "sad", null, null, null, null, null, null, null);
    }

    private static ArtistResponse artist(int id, String name, boolean group) {
        return new ArtistResponse(id, id + 1000, name, "en", group, null, null, null, null, "4세대", "4th Gen", 2022,
                null, null, null, null, null, null, null);
    }

    private static FoodResponse food(int id, String name, int spice) {
        return new FoodResponse(id, name, "en", name, name, "STEW", "Stew", spice, false, false, false, false, null,
                null, null, null, null, null);
    }
}
