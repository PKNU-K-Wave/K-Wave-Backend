package com.init.kwave.video.service;

import com.init.kwave.filming.service.FilmingLocationService;
import com.init.kwave.foodscene.service.FoodSceneService;

import com.init.kwave.common.response.YearCountRow;
import com.init.kwave.common.util.ImageUrls;
import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.video.dto.ActorResponse;
import com.init.kwave.video.dto.FamousLineResponse;
import com.init.kwave.video.dto.OttLinkResponse;
import com.init.kwave.video.dto.TrailerResponse;
import com.init.kwave.video.dto.OstResponse;
import com.init.kwave.video.dto.RelatedContentResponse;
import com.init.kwave.video.dto.VideoListFilter;
import com.init.kwave.video.dto.VideoRankResponse;
import com.init.kwave.video.dto.VideoResponse;
import com.init.kwave.video.dto.VideoSummaryResponse;
import com.init.kwave.video.entity.Actor;
import com.init.kwave.video.entity.FamousLine;
import com.init.kwave.video.entity.FamousLineTranslation;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.entity.VideoCulturalBackground;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.FamousLineRepository;
import com.init.kwave.video.repository.FamousLineTranslationRepository;
import com.init.kwave.video.repository.VideoActorRepository;
import com.init.kwave.video.repository.VideoCulturalBackgroundRepository;
import com.init.kwave.video.repository.VideoGenreRepository;
import com.init.kwave.video.repository.VideoOstRepository;
import com.init.kwave.video.repository.VideoOttLinkRepository;
import com.init.kwave.video.repository.VideoTrailerRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.repository.VideoSpecifications;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.entity.Song;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VideoService {

    private static final int MAX_OSTS = 50;
    // 상세 화면에 바로 보여 줄 연관 작품 수 (전체는 /videos/{id}/related 로 페이지 조회)
    private static final int DETAIL_RELATED_SIZE = 12;
    private static final String OST_RELATION = "OST_OF";
    // 평점순 정렬(오름·내림 모두)에서 이 투표 수 미만인 작품은 뒤로 보낸다 (투표 몇 표로 평점이 튀는 작품이 맨 위에 오지 않게)
    private static final int RATING_VOTE_FLOOR = 30;
    // 연도별 화제작에서 빼는 장르 (평점 랭킹 /videos/top 의 기본 제외와 같음)
    private static final List<String> YEAR_EXCLUDED_GENRES = List.of("DOCUMENTARY");
    // NOT IN 에 빈 목록을 넘기지 않기 위한 자리값 (실제 content_id 는 1 부터)
    private static final int NO_CONTENT_ID = -1;

    private final VideoRepository videoRepository;
    private final VideoBatchLoader videoBatchLoader;
    private final RelatedVideoService relatedVideoService;
    private final GenreService genreService;
    private final VideoOstRepository videoOstRepository;
    private final ActorRepository actorRepository;
    private final FamousLineRepository famousLineRepository;
    private final FamousLineTranslationRepository famousLineTranslationRepository;
    private final VideoOttLinkRepository videoOttLinkRepository;
    private final VideoTrailerRepository videoTrailerRepository;
    private final VideoGenreRepository videoGenreRepository;
    private final VideoActorRepository videoActorRepository;
    private final ContentTranslationRepository contentTranslationRepository;
    private final ContentRelationRepository contentRelationRepository;
    private final SeasonInfoParser seasonInfoParser;
    private final VideoCulturalBackgroundRepository culturalBackgroundRepository;
    private final ActorNameLoader actorNameLoader;
    private final DirectorNameLoader directorNameLoader;
    private final CharacterNameLoader characterNameLoader;
    private final FoodSceneService foodSceneService;
    private final FilmingLocationService filmingLocationService;

    // 비디오 목록을 페이지 단위로 조회한다 (타입/장르 필터, 배치 조회로 N+1 제거)
    public Page<VideoSummaryResponse> getVideos(VideoListFilter filter, String language, Pageable pageable) {
        return toSummaryPage(queryVideos(filter, pageable), language);
    }

    // 같은 감독(TMDB 인물 번호 기준)의 다른 작품을 투표 수(많이 본 순)로 limit 편까지. 감독 번호가 없으면 빈 목록
    public List<VideoSummaryResponse> getOtherWorksOfDirector(Integer contentId, int limit, String language) {
        Video video = videoRepository.findById(contentId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 영상입니다."));
        Long director = video.getDirectorTmdbId();
        if (director == null) {
            return List.of();
        }
        Specification<Video> sameDirector = (root, query, cb) -> cb.and(
                cb.equal(root.get("directorTmdbId"), director), cb.notEqual(root.get("contentId"), contentId));
        Pageable pageable = PageRequest.of(0, limit, Sort.by(Sort.Order.desc("voteCount"), Sort.Order.asc("contentId")));
        return toSummaryPage(videoRepository.findAll(sameDirector, pageable), language).getContent();
    }

    // 영상 여러 편을 준 순서대로 목록 응답으로 (없는 영상은 빠짐). 챗봇 비슷한 작품 찾기에서 씀 (#167)
    public List<VideoSummaryResponse> getVideosInOrder(List<Integer> contentIds, String language) {
        if (contentIds.isEmpty()) {
            return List.of();
        }
        Map<Integer, Video> byId = new HashMap<>();
        videoRepository.findByContentIdIn(contentIds).forEach(video -> byId.put(video.getContentId(), video));
        List<Video> videos = contentIds.stream().map(byId::get).filter(java.util.Objects::nonNull).toList();
        return toSummaryPage(new PageImpl<>(videos), language).getContent();
    }

    // 영상 페이지를 목록 응답으로 (번역·장르·연관 수·감독 이름을 배치로 읽어 N+1 제거)
    private Page<VideoSummaryResponse> toSummaryPage(Page<Video> page, String language) {
        List<Integer> contentIds = page.getContent().stream().map(Video::getContentId).toList();
        Map<Integer, ContentTranslation> translationMap = videoBatchLoader.translations(contentIds, language);
        Map<Integer, List<String>> genreMap = videoBatchLoader.genres(contentIds, language);
        Map<Integer, List<String>> genreCodeMap = videoBatchLoader.genreCodes(contentIds);
        Map<Integer, RelationSummary> relationMap = loadRelationMap(contentIds);
        Map<Long, String> directorNames = directorNameLoader.names(
                page.getContent().stream().map(Video::getDirectorTmdbId).toList(), language);

        return page.map(video -> toSummaryResponse(video, translationMap, genreMap, genreCodeMap, relationMap, directorNames));
    }

    // 그해 공개된 드라마·영화를 투표 수(많이 본 순)로 limit 편까지 조회한다. 다큐는 빼고, 전체 개수는 totalElements
    // 평점순은 연도 하나로 좁히면 투표 몇 표짜리 작품이 위로 오거나(하한 없음) 거의 남지 않아서(하한 100) 쓰지 않는다
    public Page<VideoSummaryResponse> getPopularVideosOfYear(int year, int limit, String language) {
        VideoListFilter filter = new VideoListFilter(null, null, year, year, null, null, YEAR_EXCLUDED_GENRES);
        Pageable pageable = PageRequest.of(0, limit, Sort.by(Sort.Order.desc("voteCount"), Sort.Order.asc("contentId")));
        return getVideos(filter, language, pageable);
    }

    // 공개 연도별 영상 수 (그해 화제작과 같이 다큐는 뺀다, 연도 오름차순)
    public Map<Integer, Long> countVideosByYear() {
        List<Integer> excludedIds = new ArrayList<>(findContentIdsByGenres(YEAR_EXCLUDED_GENRES));
        if (excludedIds.isEmpty()) {
            excludedIds.add(NO_CONTENT_ID);
        }
        Map<Integer, Long> counts = new LinkedHashMap<>();
        for (YearCountRow row : videoRepository.countByReleaseYearExcluding(excludedIds)) {
            counts.put(row.getReleaseYear(), row.getTotal());
        }
        return counts;
    }

    // 평점 랭킹 상위 N건을 조회한다 (최소 투표수 이상, 동점은 투표수로 2차 정렬)
    public List<VideoRankResponse> getTopVideos(VideoListFilter filter, int limit, String language) {
        Pageable pageable = PageRequest.of(0, limit,
                Sort.by(Sort.Order.desc("voteAverage"), Sort.Order.desc("voteCount"), Sort.Order.asc("contentId")));
        List<Video> videos = queryVideos(filter, pageable).getContent();

        List<Integer> contentIds = videos.stream().map(Video::getContentId).toList();
        Map<Integer, ContentTranslation> translationMap = videoBatchLoader.translations(contentIds, language);
        Map<Integer, List<String>> genreMap = videoBatchLoader.genres(contentIds, language);
        Map<Integer, List<String>> genreCodeMap = videoBatchLoader.genreCodes(contentIds);

        List<VideoRankResponse> ranked = new ArrayList<>();
        int rank = 1;
        for (Video video : videos) {
            ranked.add(toRankResponse(video, rank++, translationMap, genreMap, genreCodeMap));
        }
        return ranked;
    }

    private VideoRankResponse toRankResponse(
            Video video,
            int rank,
            Map<Integer, ContentTranslation> translationMap,
            Map<Integer, List<String>> genreMap,
            Map<Integer, List<String>> genreCodeMap) {
        Integer contentId = video.getContentId();
        ContentTranslation translation = translationMap.get(contentId);

        return new VideoRankResponse(
                rank,
                contentId,
                video.getContent().getSubcategory().getCode(),
                translation == null ? video.getTitle() : translation.getTitle(),
                translation == null ? null : translation.getLanguage(),
                video.getPosterUrl(),
                ImageUrls.posterThumb(video.getPosterUrl()),
                video.getVoteAverage(),
                video.getVoteCount(),
                video.getReleaseDate(),
                genreMap.getOrDefault(contentId, List.of()),
                genreCodeMap.getOrDefault(contentId, List.of())
        );
    }

    // 타입/장르 유무에 따라 알맞은 페이지 쿼리를 고른다
    private Page<Video> queryVideos(VideoListFilter filter, Pageable pageable) {
        Specification<Video> spec = VideoSpecifications.all();
        if (filter.type() != null && !filter.type().isBlank()) {
            spec = spec.and(VideoSpecifications.hasType(filter.type().trim().toUpperCase()));
        }
        if (filter.yearFrom() != null) {
            spec = spec.and(VideoSpecifications.releasedFromYear(filter.yearFrom()));
        }
        if (filter.yearTo() != null) {
            spec = spec.and(VideoSpecifications.releasedUntilYear(filter.yearTo()));
        }
        if (!filter.genres().isEmpty()) {
            List<Integer> genreContentIds = findContentIdsByGenres(filter.genres());
            if (genreContentIds.isEmpty()) {
                return Page.empty(pageable);
            }
            spec = spec.and(VideoSpecifications.inContentIds(genreContentIds));
        }
        if (!filter.excludeGenres().isEmpty()) {
            List<Integer> excludedIds = findContentIdsByGenres(filter.excludeGenres());
            if (!excludedIds.isEmpty()) {
                spec = spec.and(VideoSpecifications.notInContentIds(excludedIds));
            }
        }
        if (Boolean.TRUE.equals(filter.hasOst())) {
            spec = spec.and(VideoSpecifications.hasOst());
        }
        if (filter.minVoteCount() != null && filter.minVoteCount() > 0) {
            spec = spec.and(VideoSpecifications.hasMinVoteCount(filter.minVoteCount()));
        }
        Sort.Order ratingOrder = pageable.getSort().getOrderFor("voteAverage");
        if (ratingOrder != null && isFirstOrder(pageable.getSort(), ratingOrder)) {
            spec = spec.and(VideoSpecifications.orderByRatingWithVoteFloor(RATING_VOTE_FLOOR, ratingOrder.isAscending()));
            pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        }
        return videoRepository.findAll(spec, pageable);
    }

    // 요청한 장르(공통 코드 또는 원본 이름) 중 하나라도 가진 영상 contentId
    private List<Integer> findContentIdsByGenres(List<String> genres) {
        Set<String> genreNames = genreService.resolveGenreNames(genres);
        return genreNames.isEmpty() ? List.of() : videoGenreRepository.findContentIdsByGenreNames(genreNames);
    }

    // 주어진 정렬 기준이 정렬의 첫 번째 기준인지 확인한다
    private boolean isFirstOrder(Sort sort, Sort.Order order) {
        return sort.stream().findFirst().map(order::equals).orElse(false);
    }

    public VideoResponse getVideo(Integer contentId, String language) {
        log.debug("비디오 조회 요청: contentId={}, language={}", contentId, language);

        Video video = videoRepository.findById(contentId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Video not found: " + contentId));

        Map<Integer, String> characterMap = loadCharacterMap(contentId);
        List<Actor> cast = actorRepository.findAllByContentId(contentId);
        Map<Integer, String> actorNames = actorNameLoader.names(cast.stream().map(Actor::getActorId).toList(), language);
        Map<String, String> characterNames = characterNameLoader.names(characterMap.values(), language);
        List<ActorResponse> actors = cast.stream()
                .map(actor -> toActorResponse(actor, characterMap, actorNames, characterNames))
                .toList();
        Long directorId = video.getDirectorTmdbId();
        String director = directorId == null ? video.getDirector() : DirectorNameLoader.nameOf(
                directorNameLoader.names(List.of(directorId), language), directorId, video.getDirector());

        List<FamousLineResponse> famousLines = loadFamousLines(contentId, language);
        ContentTranslation translation = findTranslation(contentId, language);

        Page<OstResponse> osts = loadOsts(contentId, PageRequest.of(0, MAX_OSTS), language);
        Page<RelatedContentResponse> related =
                relatedVideoService.getRelated(contentId, language, PageRequest.of(0, DETAIL_RELATED_SIZE));

        return new VideoResponse(
                video.getContentId(),
                video.getContent().getSubcategory().getCode(),
                translation == null ? video.getTitle() : translation.getTitle(),
                translation == null ? null : translation.getDescription(),
                translation == null ? null : translation.getLanguage(),
                loadCulturalBackground(contentId, language),
                video.getReleaseDate(),
                video.getVoteAverage(),
                video.getVoteCount(),
                director,
                video.getDirector(),
                video.getPosterUrl(),
                ImageUrls.posterThumb(video.getPosterUrl()),
                video.getSeasonCount(),
                video.getTotalEpisodes(),
                seasonInfoParser.parse(video.getSeasonInfo(), language),
                videoBatchLoader.genres(List.of(contentId), language).getOrDefault(contentId, List.of()),
                videoBatchLoader.genreCodes(List.of(contentId)).getOrDefault(contentId, List.of()),
                actors,
                famousLines,
                osts.getContent(),
                osts.getTotalElements(),
                related.getContent(),
                related.getTotalElements(),
                foodSceneService.foodsOfVideo(contentId, language),
                loadOttLinks(contentId),
                loadTrailer(contentId),
                filmingLocationService.locationsOfVideo(contentId, language)
        );
    }

    // 작품의 OTT 바로가기 (OTT 이름 순), 없으면 빈 목록
    private List<OttLinkResponse> loadOttLinks(Integer contentId) {
        return videoOttLinkRepository.findByContentIdOrderByProvider(contentId).stream()
                .map(OttLinkResponse::from)
                .toList();
    }

    // 작품의 유튜브 예고편, 없으면 null
    private TrailerResponse loadTrailer(Integer contentId) {
        return videoTrailerRepository.findById(contentId)
                .map(TrailerResponse::from)
                .orElse(null);
    }

    // 영상의 연관 작품 전체를 페이지로 조회한다. 없는 영상이면 404
    public Page<RelatedContentResponse> getRelatedVideos(Integer contentId, String language, Pageable pageable) {
        if (!videoRepository.existsById(contentId)) {
            throw new EntityNotFoundException("Video not found: " + contentId);
        }
        return relatedVideoService.getRelated(contentId, language, pageable);
    }

    // 영상의 OST 곡 전체를 발매일 오름차순으로 페이지 조회한다. 없는 영상이면 404
    public Page<OstResponse> getVideoOsts(Integer contentId, Pageable pageable, String language) {
        if (!videoRepository.existsById(contentId)) {
            throw new EntityNotFoundException("Video not found: " + contentId);
        }
        return loadOsts(contentId, pageable, language);
    }

    // 영상에 연결된 OST 곡을 발매일 오름차순으로 한 페이지 조회한다 (전체 곡 수는 totalElements).
    // 곡 제목·가수 이름은 요청 언어 번역, 없으면 한국어 원문
    private Page<OstResponse> loadOsts(Integer contentId, Pageable pageable, String language) {
        Page<Song> songs = videoOstRepository.findOstsByVideoContentId(contentId, pageable);
        Map<Integer, ContentTranslation> titles = videoBatchLoader.translations(
                SongResponse.titleContentIds(songs.getContent()), language);
        return songs
                .map(song -> new OstResponse(
                        song.getSongId(),
                        song.getContent().getContentId(),
                        translatedTitle(titles, song.getContent().getContentId(), song.getTitle()),
                        song.getArtist().getArtistId(),
                        translatedTitle(titles, song.getArtist().getContent().getContentId(), song.getArtist().getName()),
                        song.getAlbumImgUrl(),
                        song.getReleaseDate()));
    }

    // 번역 제목이 있으면 번역, 없으면 원문 (곡·아티스트는 한국어 번역 행이 없어 원문이 한국어)
    private static String translatedTitle(Map<Integer, ContentTranslation> titles, Integer contentId, String original) {
        ContentTranslation translation = titles.get(contentId);
        return translation == null ? original : translation.getTitle();
    }

    private VideoSummaryResponse toSummaryResponse(
            Video video,
            Map<Integer, ContentTranslation> translationMap,
            Map<Integer, List<String>> genreMap,
            Map<Integer, List<String>> genreCodeMap,
            Map<Integer, RelationSummary> relationMap,
            Map<Long, String> directorNames) {
        Integer contentId = video.getContentId();
        ContentTranslation translation = translationMap.get(contentId);
        String description = translation == null ? null : translation.getDescription();
        RelationSummary relations = relationMap.getOrDefault(contentId, RelationSummary.EMPTY);

        return new VideoSummaryResponse(
                contentId,
                video.getContent().getSubcategory().getCode(),
                translation == null ? video.getTitle() : translation.getTitle(),
                description,
                TextSummary.shorten(description, TextSummary.CARD_LENGTH),
                translation == null ? null : translation.getLanguage(),
                video.getReleaseDate(),
                video.getVoteAverage(),
                video.getVoteCount(),
                DirectorNameLoader.nameOf(directorNames, video.getDirectorTmdbId(), video.getDirector()),
                video.getDirector(),
                video.getPosterUrl(),
                ImageUrls.posterThumb(video.getPosterUrl()),
                genreMap.getOrDefault(contentId, List.of()),
                genreCodeMap.getOrDefault(contentId, List.of()),
                relations.allIds(),
                relations.relatedCount(),
                relations.ostCount()
        );
    }

    // contentId 별 연관 콘텐츠 ID 목록을 한 번에 조회한다
    // 목록 카드의 연관 정보: 프론트 호환용 전체 ID, 상세와 같은 기준의 연관 영상 수, OST 곡 수
    private record RelationSummary(List<Integer> allIds, int relatedCount, int ostCount) {
        private static final RelationSummary EMPTY = new RelationSummary(List.of(), 0, 0);
    }

    // contentId 별 연관 정보를 한 번에 조회한다. OST_OF 는 곡이라 연관 영상 수에서 빼고 OST 수로 따로 센다.
    // FOOD_IN(작품 속 음식)도 영상이 아니라 연관 영상 수에서 뺀다 (전체 ID 목록에는 그대로 둔다)
    private Map<Integer, RelationSummary> loadRelationMap(List<Integer> contentIds) {
        if (contentIds.isEmpty()) {
            return Map.of();
        }
        Set<Integer> idSet = new HashSet<>(contentIds);
        Map<Integer, Set<Integer>> allIds = new HashMap<>();
        Map<Integer, Set<Integer>> videoIds = new HashMap<>();
        Map<Integer, Set<Integer>> ostIds = new HashMap<>();
        for (ContentRelation relation : contentRelationRepository.findAllByContentIdIn(contentIds)) {
            String type = relation.getRelationType();
            collectRelation(relation.getSourceContentId(), relation.getTargetContentId(), idSet, type, allIds, videoIds, ostIds);
            collectRelation(relation.getTargetContentId(), relation.getSourceContentId(), idSet, type, allIds, videoIds, ostIds);
        }
        Map<Integer, RelationSummary> map = new HashMap<>();
        allIds.forEach((id, ids) -> map.put(id, new RelationSummary(List.copyOf(ids),
                videoIds.getOrDefault(id, Set.of()).size(), ostIds.getOrDefault(id, Set.of()).size())));
        return map;
    }

    // owner 가 이번 목록의 영상이면 other 를 연관 대상으로 모은다
    private void collectRelation(Integer owner, Integer other, Set<Integer> idSet, String type,
                                 Map<Integer, Set<Integer>> allIds, Map<Integer, Set<Integer>> videoIds,
                                 Map<Integer, Set<Integer>> ostIds) {
        if (!idSet.contains(owner)) {
            return;
        }
        allIds.computeIfAbsent(owner, key -> new LinkedHashSet<>()).add(other);
        if (OST_RELATION.equals(type)) {
            ostIds.computeIfAbsent(owner, key -> new HashSet<>()).add(other);
        } else if (!FoodSceneService.RELATION_TYPE.equals(type)) {
            videoIds.computeIfAbsent(owner, key -> new HashSet<>()).add(other);
        }
    }

    private ContentTranslation findTranslation(Integer contentId, String language) {
        String requestedLanguage = language == null || language.isBlank() ? "en" : language;
        return contentTranslationRepository.findByContentIdAndLanguage(contentId, requestedLanguage)
                .or(() -> contentTranslationRepository.findByContentIdAndLanguage(contentId, "ko"))
                .orElse(null);
    }

    // 요청 언어의 문화 배경 설명을 찾고, 없으면 한국어로 폴백한다. 없으면 null
    private String loadCulturalBackground(Integer contentId, String language) {
        String requestedLanguage = language == null || language.isBlank() ? "en" : language;
        return culturalBackgroundRepository.findByContentIdAndLanguage(contentId, requestedLanguage)
                .or(() -> culturalBackgroundRepository.findByContentIdAndLanguage(contentId, "ko"))
                .map(VideoCulturalBackground::getBackgroundText)
                .orElse(null);
    }

    private List<FamousLineResponse> loadFamousLines(Integer contentId, String language) {
        List<FamousLine> lines = famousLineRepository.findByContentIdOrderByLineOrder(contentId);
        if (lines.isEmpty()) {
            return List.of();
        }

        List<Integer> lineIds = lines.stream().map(FamousLine::getLineId).toList();
        Map<Integer, String> translationMap = famousLineTranslationRepository
                .findByLineIdInAndLanguage(lineIds, language)
                .stream()
                .collect(Collectors.toMap(
                        FamousLineTranslation::getLineId,
                        FamousLineTranslation::getLineText,
                        (a, b) -> a
                ));

        return lines.stream()
                .map(line -> new FamousLineResponse(
                        line.getLineId(),
                        translationMap.getOrDefault(line.getLineId(), line.getLineText())
                ))
                .toList();
    }

    // 작품의 배우별 배역명을 한 번에 조회한다
    private Map<Integer, String> loadCharacterMap(Integer contentId) {
        Map<Integer, String> map = new HashMap<>();
        videoActorRepository.findByContentId(contentId)
                .forEach(link -> map.put(link.getActorId(), link.getCharacterName()));
        return map;
    }

    // 배우 이름은 요청 언어 이름(없으면 원문), 원문은 originalName 으로 같이 보낸다
    private ActorResponse toActorResponse(Actor actor, Map<Integer, String> characterMap, Map<Integer, String> actorNames,
                                          Map<String, String> characterNames) {
        String character = characterMap.get(actor.getActorId());
        return new ActorResponse(
                actor.getActorId(),
                actorNames.getOrDefault(actor.getActorId(), actor.getName()),
                actor.getName(),
                actor.getProfileUrl(),
                ImageUrls.profileThumb(actor.getProfileUrl()),
                character == null ? null : characterNames.getOrDefault(character, character),
                character
        );
    }
}
