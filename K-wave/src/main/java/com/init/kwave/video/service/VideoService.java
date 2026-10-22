package com.init.kwave.video.service;

import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.video.dto.ActorResponse;
import com.init.kwave.video.dto.FamousLineResponse;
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
import com.init.kwave.video.repository.GenreRepository;
import com.init.kwave.video.repository.VideoActorRepository;
import com.init.kwave.video.repository.VideoCulturalBackgroundRepository;
import com.init.kwave.video.repository.VideoGenreRepository;
import com.init.kwave.video.repository.VideoOstRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.repository.VideoSpecifications;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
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
    private static final String OST_RELATION = "OST_OF";
    // 평점순 정렬(오름·내림 모두)에서 이 투표 수 미만인 작품은 뒤로 보낸다 (투표 몇 표로 평점이 튀는 작품이 맨 위에 오지 않게)
    private static final int RATING_VOTE_FLOOR = 30;

    private final VideoRepository videoRepository;
    private final VideoOstRepository videoOstRepository;
    private final ActorRepository actorRepository;
    private final FamousLineRepository famousLineRepository;
    private final FamousLineTranslationRepository famousLineTranslationRepository;
    private final GenreRepository genreRepository;
    private final VideoGenreRepository videoGenreRepository;
    private final VideoActorRepository videoActorRepository;
    private final ContentTranslationRepository contentTranslationRepository;
    private final ContentRelationRepository contentRelationRepository;
    private final SeasonInfoParser seasonInfoParser;
    private final VideoCulturalBackgroundRepository culturalBackgroundRepository;

    // 비디오 목록을 페이지 단위로 조회한다 (타입/장르 필터, 배치 조회로 N+1 제거)
    public Page<VideoSummaryResponse> getVideos(VideoListFilter filter, String language, Pageable pageable) {
        Page<Video> page = queryVideos(filter, pageable);

        List<Integer> contentIds = page.getContent().stream().map(Video::getContentId).toList();
        Map<Integer, ContentTranslation> translationMap = loadTranslations(contentIds, language);
        Map<Integer, List<String>> genreMap = loadGenreMap(contentIds);
        Map<Integer, RelationSummary> relationMap = loadRelationMap(contentIds);

        return page.map(video -> toSummaryResponse(video, translationMap, genreMap, relationMap));
    }

    // 평점 랭킹 상위 N건을 조회한다 (최소 투표수 이상, 동점은 투표수로 2차 정렬)
    public List<VideoRankResponse> getTopVideos(VideoListFilter filter, int limit, String language) {
        Pageable pageable = PageRequest.of(0, limit,
                Sort.by(Sort.Order.desc("voteAverage"), Sort.Order.desc("voteCount"), Sort.Order.asc("contentId")));
        List<Video> videos = queryVideos(filter, pageable).getContent();

        List<Integer> contentIds = videos.stream().map(Video::getContentId).toList();
        Map<Integer, ContentTranslation> translationMap = loadTranslations(contentIds, language);
        Map<Integer, List<String>> genreMap = loadGenreMap(contentIds);

        List<VideoRankResponse> ranked = new ArrayList<>();
        int rank = 1;
        for (Video video : videos) {
            ranked.add(toRankResponse(video, rank++, translationMap, genreMap));
        }
        return ranked;
    }

    private VideoRankResponse toRankResponse(
            Video video,
            int rank,
            Map<Integer, ContentTranslation> translationMap,
            Map<Integer, List<String>> genreMap) {
        Integer contentId = video.getContentId();
        ContentTranslation translation = translationMap.get(contentId);

        return new VideoRankResponse(
                rank,
                contentId,
                video.getContent().getSubcategory().getCode(),
                translation == null ? video.getTitle() : translation.getTitle(),
                video.getPosterUrl(),
                ImageUrls.posterThumb(video.getPosterUrl()),
                video.getVoteAverage(),
                video.getVoteCount(),
                video.getReleaseDate(),
                genreMap.getOrDefault(contentId, List.of())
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
        if (filter.genre() != null && !filter.genre().isBlank()) {
            List<Integer> genreContentIds = videoGenreRepository.findContentIdsByGenreName(filter.genre().trim());
            if (genreContentIds.isEmpty()) {
                return Page.empty(pageable);
            }
            spec = spec.and(VideoSpecifications.inContentIds(genreContentIds));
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
        List<ActorResponse> actors = actorRepository.findAllByContentId(contentId)
                .stream()
                .map(actor -> toActorResponse(actor, characterMap))
                .toList();

        List<FamousLineResponse> famousLines = loadFamousLines(contentId, language);
        ContentTranslation translation = findTranslation(contentId, language);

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
                video.getDirector(),
                video.getPosterUrl(),
                ImageUrls.posterThumb(video.getPosterUrl()),
                video.getSeasonCount(),
                video.getTotalEpisodes(),
                seasonInfoParser.parse(video.getSeasonInfo()),
                loadGenres(contentId),
                actors,
                famousLines,
                loadOsts(contentId),
                loadRelatedContents(contentId, language)
        );
    }

    // 영상에 연결된 OST 곡을 발매일 오름차순으로 최대 MAX_OSTS 곡까지 조회한다
    private List<OstResponse> loadOsts(Integer contentId) {
        return videoOstRepository.findOstsByVideoContentId(contentId, PageRequest.of(0, MAX_OSTS))
                .stream()
                .map(song -> new OstResponse(
                        song.getSongId(),
                        song.getContent().getContentId(),
                        song.getTitle(),
                        song.getArtist().getArtistId(),
                        song.getArtist().getName(),
                        song.getAlbumImgUrl(),
                        song.getReleaseDate()))
                .toList();
    }

    private VideoSummaryResponse toSummaryResponse(
            Video video,
            Map<Integer, ContentTranslation> translationMap,
            Map<Integer, List<String>> genreMap,
            Map<Integer, RelationSummary> relationMap) {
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
                video.getDirector(),
                video.getPosterUrl(),
                ImageUrls.posterThumb(video.getPosterUrl()),
                genreMap.getOrDefault(contentId, List.of()),
                relations.allIds(),
                relations.relatedCount(),
                relations.ostCount()
        );
    }

    // 요청 언어 우선, 없으면 ko 로 폴백하는 번역을 한 번에 조회한다
    private Map<Integer, ContentTranslation> loadTranslations(List<Integer> contentIds, String language) {
        if (contentIds.isEmpty()) {
            return Map.of();
        }
        String requested = language == null || language.isBlank() ? "en" : language;

        Map<Integer, ContentTranslation> map = new HashMap<>();
        contentTranslationRepository.findByContentIdInAndLanguage(contentIds, "ko")
                .forEach(t -> map.put(t.getContentId(), t));
        if (!"ko".equals(requested)) {
            contentTranslationRepository.findByContentIdInAndLanguage(contentIds, requested)
                    .forEach(t -> map.put(t.getContentId(), t));
        }
        return map;
    }

    // contentId 별 장르명 목록을 한 번에 조회한다
    private Map<Integer, List<String>> loadGenreMap(List<Integer> contentIds) {
        if (contentIds.isEmpty()) {
            return Map.of();
        }
        Map<Integer, List<String>> map = new HashMap<>();
        genreRepository.findAllByContentIdIn(contentIds).forEach(row ->
                map.computeIfAbsent(row.getContentId(), key -> new ArrayList<>()).add(row.getGenreName()));
        return map;
    }

    // contentId 별 연관 콘텐츠 ID 목록을 한 번에 조회한다
    // 목록 카드의 연관 정보: 프론트 호환용 전체 ID, 상세와 같은 기준의 연관 영상 수, OST 곡 수
    private record RelationSummary(List<Integer> allIds, int relatedCount, int ostCount) {
        private static final RelationSummary EMPTY = new RelationSummary(List.of(), 0, 0);
    }

    // contentId 별 연관 정보를 한 번에 조회한다. OST_OF 는 곡이라 연관 영상 수에서 빼고 OST 수로 따로 센다
    private Map<Integer, RelationSummary> loadRelationMap(List<Integer> contentIds) {
        if (contentIds.isEmpty()) {
            return Map.of();
        }
        Set<Integer> idSet = new HashSet<>(contentIds);
        Map<Integer, Set<Integer>> allIds = new HashMap<>();
        Map<Integer, Set<Integer>> videoIds = new HashMap<>();
        Map<Integer, Set<Integer>> ostIds = new HashMap<>();
        for (ContentRelation relation : contentRelationRepository.findAllByContentIdIn(contentIds)) {
            boolean isOst = OST_RELATION.equals(relation.getRelationType());
            collectRelation(relation.getSourceContentId(), relation.getTargetContentId(), idSet, isOst, allIds, videoIds, ostIds);
            collectRelation(relation.getTargetContentId(), relation.getSourceContentId(), idSet, isOst, allIds, videoIds, ostIds);
        }
        Map<Integer, RelationSummary> map = new HashMap<>();
        allIds.forEach((id, ids) -> map.put(id, new RelationSummary(List.copyOf(ids),
                videoIds.getOrDefault(id, Set.of()).size(), ostIds.getOrDefault(id, Set.of()).size())));
        return map;
    }

    // owner 가 이번 목록의 영상이면 other 를 연관 대상으로 모은다
    private void collectRelation(Integer owner, Integer other, Set<Integer> idSet, boolean isOst,
                                 Map<Integer, Set<Integer>> allIds, Map<Integer, Set<Integer>> videoIds,
                                 Map<Integer, Set<Integer>> ostIds) {
        if (!idSet.contains(owner)) {
            return;
        }
        allIds.computeIfAbsent(owner, key -> new LinkedHashSet<>()).add(other);
        (isOst ? ostIds : videoIds).computeIfAbsent(owner, key -> new HashSet<>()).add(other);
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

    private List<String> loadGenres(Integer contentId) {
        return genreRepository.findAllByContentId(contentId)
                .stream()
                .map(genre -> genre.getName())
                .toList();
    }

    // 연관 콘텐츠를 카드 렌더링에 필요한 정보까지 담아 반환한다 (배치 조회로 N+1 방지)
    private List<RelatedContentResponse> loadRelatedContents(Integer contentId, String language) {
        List<ContentRelation> relations = contentRelationRepository.findAllByContentId(contentId);
        if (relations.isEmpty()) {
            return List.of();
        }

        Map<Integer, String> relationTypeByContentId = new LinkedHashMap<>();
        for (ContentRelation relation : relations) {
            relationTypeByContentId.putIfAbsent(otherContentId(relation, contentId), relation.getRelationType());
        }

        List<Integer> relatedIds = new ArrayList<>(relationTypeByContentId.keySet());
        Map<Integer, ContentTranslation> translationMap = loadTranslations(relatedIds, language);
        Map<Integer, Video> videoMap = videoRepository.findByContentIdIn(relatedIds).stream()
                .collect(Collectors.toMap(Video::getContentId, video -> video));

        List<RelatedContentResponse> result = new ArrayList<>();
        for (Integer relatedId : relatedIds) {
            Video video = videoMap.get(relatedId);
            if (video == null) {
                continue; // 현재 연관 데이터는 영상뿐 · 그 외 타입은 스킵
            }
            ContentTranslation translation = translationMap.get(relatedId);
            result.add(new RelatedContentResponse(
                    relatedId,
                    video.getContent().getSubcategory().getCode(),
                    translation == null ? video.getTitle() : translation.getTitle(),
                    video.getPosterUrl(),
                    ImageUrls.posterThumb(video.getPosterUrl()),
                    relationTypeByContentId.get(relatedId)
            ));
        }
        return result;
    }

    private Integer otherContentId(ContentRelation relation, Integer contentId) {
        return contentId.equals(relation.getSourceContentId())
                ? relation.getTargetContentId()
                : relation.getSourceContentId();
    }

    private List<FamousLineResponse> loadFamousLines(Integer contentId, String language) {
        List<FamousLine> lines = famousLineRepository.findByContentId(contentId);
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

    private ActorResponse toActorResponse(Actor actor, Map<Integer, String> characterMap) {
        return new ActorResponse(
                actor.getActorId(),
                actor.getName(),
                actor.getProfileUrl(),
                ImageUrls.profileThumb(actor.getProfileUrl()),
                characterMap.get(actor.getActorId())
        );
    }
}
