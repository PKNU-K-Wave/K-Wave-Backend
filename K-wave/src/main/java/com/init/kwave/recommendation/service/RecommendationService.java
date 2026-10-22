package com.init.kwave.recommendation.service;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.common.util.ImageUrls;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.video.dto.RelatedContentResponse;
import com.init.kwave.video.dto.SharedActorResponse;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.GenreRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.RelatedVideoService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecommendationService {

    private static final int MAX_LIMIT = 20;
    private static final String DEFAULT_LANGUAGE = "en";
    // 점수가 같으면 투표가 충분한 작품 → 평점 → 제목 순 (투표 몇 표로 평점이 튀는 작품이 위로 오지 않게)
    private static final int VOTE_FLOOR = 30;
    private static final Comparator<RecommendationResponse> RANKING =
            Comparator.comparingInt(RecommendationResponse::score).reversed()
                    .thenComparing(r -> r.voteCount() != null && r.voteCount() >= VOTE_FLOOR, Comparator.reverseOrder())
                    .thenComparing(RecommendationResponse::voteAverage, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(RecommendationResponse::title, String.CASE_INSENSITIVE_ORDER);

    private final VideoRepository videoRepository;
    private final GenreRepository genreRepository;
    private final SongRepository songRepository;
    private final ArtistRepository artistRepository;
    private final ContentRelationRepository contentRelationRepository;
    private final RelatedVideoService relatedVideoService;

    public List<RecommendationResponse> recommend(
            List<String> categories,
            List<String> preferredTags,
            int requestedLimit
    ) {
        return recommend(categories, preferredTags, requestedLimit, null);
    }

    // contentId 를 주면 그 영상과 같은 배우가 나온 작품을, 아무 조건도 없으면 영상 인기작을 추천한다
    public List<RecommendationResponse> recommend(
            List<String> categories,
            List<String> preferredTags,
            int requestedLimit,
            Integer contentId
    ) {
        int limit = Math.max(1, Math.min(requestedLimit, MAX_LIMIT));
        if (contentId != null) {
            return relatedRecommendations(contentId, limit);
        }
        Set<String> normalizedCategories = normalizeValues(categories);
        List<String> tags = splitValues(preferredTags);
        if (normalizedCategories.isEmpty() && tags.isEmpty()) {
            normalizedCategories = Set.of("video");
        }

        boolean includeAllForTagSearch = normalizedCategories.isEmpty();
        List<RecommendationResponse> candidates = new ArrayList<>();

        if (includeAllForTagSearch || includesVideo(normalizedCategories)) {
            candidates.addAll(videoRecommendations(normalizedCategories, tags));
        }
        if (includeAllForTagSearch || includesSongs(normalizedCategories)) {
            candidates.addAll(songRecommendations(tags));
        }
        if (includeAllForTagSearch || includesArtists(normalizedCategories)) {
            candidates.addAll(artistRecommendations(tags));
        }

        return candidates.stream()
                .filter(candidate -> candidate.score() > 0)
                .filter(candidate -> tags.isEmpty() || candidate.tags().stream()
                        .anyMatch(tag -> normalizeValues(tags).contains(normalize(tag))))
                .sorted(RANKING)
                .limit(limit)
                .toList();
    }

    // 영상과 같은 배우가 나온 작품을 관련도 순으로 추천한다. 영상이 아니면 404
    private List<RecommendationResponse> relatedRecommendations(Integer contentId, int limit) {
        if (!videoRepository.existsById(contentId)) {
            throw new EntityNotFoundException("Video not found: " + contentId);
        }
        List<RelatedContentResponse> related = relatedVideoService
                .getRelated(contentId, DEFAULT_LANGUAGE, PageRequest.of(0, limit)).getContent();
        List<RecommendationResponse> result = new ArrayList<>();
        for (RelatedContentResponse item : related) {
            result.add(toRelatedRecommendation(item));
        }
        return result;
    }

    private RecommendationResponse toRelatedRecommendation(RelatedContentResponse item) {
        List<String> actorNames = item.sharedActors().stream().map(SharedActorResponse::name).toList();
        return new RecommendationResponse(
                "video-" + item.contentId(),
                item.type().toLowerCase(Locale.ROOT),
                item.contentId(),
                item.contentId(),
                item.title(),
                toDisplayLabel(item.type()),
                item.posterUrl(),
                item.posterThumbUrl(),
                List.of("K-Video", toDisplayLabel(item.type())),
                "Shares actors: " + String.join(", ", actorNames),
                7 + actorNames.size() * 4,
                actorNames.stream().limit(3).toList(),
                null,
                null
        );
    }

    public List<String> availableTags(List<String> categories) {
        Set<String> selected = normalizeValues(categories);
        List<RecommendationResponse> candidates = new ArrayList<>();
        if (includesVideo(selected)) candidates.addAll(videoRecommendations(selected, List.of()));
        if (includesSongs(selected)) candidates.addAll(songRecommendations(List.of()));
        if (includesArtists(selected)) candidates.addAll(artistRecommendations(List.of()));
        Set<String> excluded = Set.of("kvideo", "kpop", "movie", "drama", "song", "idol");
        return candidates.stream().flatMap(item -> item.tags().stream())
                .filter(tag -> !normalize(tag).isBlank() && !excluded.contains(normalize(tag)))
                .distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private List<RecommendationResponse> videoRecommendations(
            Set<String> categories,
            List<String> preferredTags
    ) {
        List<Video> videos = videoRepository.findAll().stream()
                .filter(video -> matchesRequestedVideoType(video, categories))
                .toList();
        List<Integer> contentIds = videos.stream().map(Video::getContentId).toList();
        Map<Integer, List<String>> genreMap = loadGenreNames(contentIds);
        Map<Integer, List<ContentRelation>> relationMap = loadRelationsByContent(contentIds);

        return videos.stream()
                .map(video -> toVideoRecommendation(video, preferredTags, genreMap, relationMap))
                .toList();
    }

    private RecommendationResponse toVideoRecommendation(
            Video video,
            List<String> preferredTags,
            Map<Integer, List<String>> genreMap,
            Map<Integer, List<ContentRelation>> relationMap
    ) {
        Integer contentId = video.getContentId();
        String type = video.getContent().getSubcategory().getCode();
        List<ContentRelation> relations = relationMap.getOrDefault(contentId, List.of());
        List<String> candidateTags = new ArrayList<>();
        candidateTags.add("K-Video");
        candidateTags.add(toDisplayLabel(type));
        candidateTags.addAll(genreMap.getOrDefault(contentId, List.of()));

        Scoring scoring = score(
                candidateTags,
                video.getTitle() + " " + nullToEmpty(video.getDirector()),
                preferredTags,
                "K-Video",
                !relations.isEmpty()
        );

        String contentType = type.toLowerCase(Locale.ROOT);
        String subtitle = toDisplayLabel(type);
        if (video.getReleaseDate() != null) {
            subtitle += " | " + video.getReleaseDate().getYear();
        }

        return new RecommendationResponse(
                "video-" + contentId,
                contentType,
                contentId,
                contentId,
                video.getTitle(),
                subtitle,
                video.getPosterUrl(),
                ImageUrls.posterThumb(video.getPosterUrl()),
                distinct(candidateTags),
                video.getTitle() + " is selected from the K-Video catalog based on your preferences.",
                scoring.score(),
                scoring.reasons(),
                video.getVoteAverage(),
                video.getVoteCount()
        );
    }

    private List<RecommendationResponse> songRecommendations(List<String> preferredTags) {
        List<Song> songs = songRepository.findAll();
        List<Integer> contentIds = songs.stream()
                .map(song -> song.getContent().getContentId())
                .toList();
        Map<Integer, List<ContentRelation>> relationMap = loadRelationsByContent(contentIds);

        return songs.stream()
                .map(song -> toSongRecommendation(song, preferredTags, relationMap))
                .toList();
    }

    private RecommendationResponse toSongRecommendation(
            Song song,
            List<String> preferredTags,
            Map<Integer, List<ContentRelation>> relationMap
    ) {
        Artist artist = song.getArtist();
        Integer contentId = song.getContent().getContentId();
        List<ContentRelation> relations = relationMap.getOrDefault(contentId, List.of());
        List<String> candidateTags = new ArrayList<>(List.of(
                "K-POP",
                "Song",
                Boolean.TRUE.equals(artist.getIsGroup()) ? "Group" : "Solo"
        ));

        Scoring scoring = score(
                candidateTags,
                song.getTitle() + " " + artist.getName() + " " + nullToEmpty(song.getFeaturing()),
                preferredTags,
                "K-POP",
                true
        );

        return new RecommendationResponse(
                "song-" + song.getSongId(),
                "song",
                song.getSongId(),
                contentId,
                song.getTitle(),
                artist.getName(),
                song.getAlbumImgUrl(),
                ImageUrls.posterThumb(song.getAlbumImgUrl()),
                distinct(candidateTags),
                song.getTitle() + " connects you with " + artist.getName() + " and the K-POP catalog.",
                scoring.score(),
                scoring.reasons(),
                null,
                null
        );
    }

    private List<RecommendationResponse> artistRecommendations(List<String> preferredTags) {
        Set<Integer> artistIdsWithSongs = new HashSet<>(songRepository.findDistinctArtistIds());
        return artistRepository.findAll().stream()
                .map(artist -> toArtistRecommendation(artist, preferredTags, artistIdsWithSongs))
                .toList();
    }

    private RecommendationResponse toArtistRecommendation(
            Artist artist,
            List<String> preferredTags,
            Set<Integer> artistIdsWithSongs
    ) {
        boolean isGroup = Boolean.TRUE.equals(artist.getIsGroup());
        boolean hasSongs = artistIdsWithSongs.contains(artist.getArtistId());
        List<String> candidateTags = new ArrayList<>(List.of(
                "K-POP",
                "Idol",
                isGroup ? "Group" : "Solo"
        ));

        Scoring scoring = score(
                candidateTags,
                artist.getName() + " " + nullToEmpty(artist.getFandomName()),
                preferredTags,
                "K-POP",
                hasSongs
        );

        return new RecommendationResponse(
                "artist-" + artist.getArtistId(),
                "idol",
                artist.getArtistId(),
                artist.getContent().getContentId(),
                artist.getName(),
                isGroup ? "K-POP group" : "K-POP artist",
                artist.getRepImgUrl(),
                ImageUrls.posterThumb(artist.getRepImgUrl()),
                distinct(candidateTags),
                artist.getName() + " is selected from the K-POP artist catalog based on your preferences.",
                scoring.score(),
                scoring.reasons(),
                null,
                null
        );
    }

    private Scoring score(
            List<String> candidateTags,
            String searchableText,
            List<String> preferredTags,
            String categoryReason,
            boolean connected
    ) {
        int score = 7;
        List<String> reasons = new ArrayList<>();
        reasons.add(categoryReason);

        Set<String> normalizedCandidateTags = normalizeValues(candidateTags);
        String normalizedText = normalize(searchableText + " " + String.join(" ", candidateTags));

        for (String preferredTag : preferredTags) {
            String normalizedTag = normalize(preferredTag);
            if (normalizedTag.isEmpty()) {
                continue;
            }
            if (normalizedCandidateTags.contains(normalizedTag)) {
                score += 4;
                reasons.add(preferredTag);
            } else if (normalizedText.contains(normalizedTag)) {
                score += 1;
                reasons.add(preferredTag);
            }
        }

        if (connected) {
            score += 2;
            reasons.add("Connected culture");
        }

        return new Scoring(score, distinct(reasons).stream().limit(3).toList());
    }

    private boolean matchesRequestedVideoType(Video video, Set<String> categories) {
        if (categories.isEmpty() || categories.contains("video") || categories.contains("kvideo")) {
            return true;
        }
        String type = normalize(video.getContent().getSubcategory().getCode());
        return categories.contains(type);
    }

    private boolean includesVideo(Set<String> categories) {
        return categories.stream().anyMatch(value ->
                value.equals("video") || value.equals("kvideo")
                        || value.equals("movie") || value.equals("drama"));
    }

    private boolean includesSongs(Set<String> categories) {
        return categories.stream().anyMatch(value ->
                value.equals("kpop") || value.equals("song"));
    }

    private boolean includesArtists(Set<String> categories) {
        return categories.stream().anyMatch(value ->
                value.equals("kpop") || value.equals("idol") || value.equals("artist"));
    }

    // contentId 별 장르명 목록을 한 번에 조회한다 (항목별 개별 조회 제거)
    private Map<Integer, List<String>> loadGenreNames(List<Integer> contentIds) {
        if (contentIds.isEmpty()) {
            return Map.of();
        }
        Map<Integer, List<String>> map = new HashMap<>();
        genreRepository.findAllByContentIdIn(contentIds).forEach(row ->
                map.computeIfAbsent(row.getContentId(), key -> new ArrayList<>()).add(row.getGenreName()));
        return map;
    }

    // contentId 별 연관관계 목록을 한 번에 조회한다 (source/target 양방향 모두 매핑)
    private Map<Integer, List<ContentRelation>> loadRelationsByContent(List<Integer> contentIds) {
        if (contentIds.isEmpty()) {
            return Map.of();
        }
        Set<Integer> idSet = new HashSet<>(contentIds);
        Map<Integer, List<ContentRelation>> map = new HashMap<>();
        for (ContentRelation relation : contentRelationRepository.findAllByContentIdIn(contentIds)) {
            if (idSet.contains(relation.getSourceContentId())) {
                map.computeIfAbsent(relation.getSourceContentId(), key -> new ArrayList<>()).add(relation);
            }
            if (idSet.contains(relation.getTargetContentId())) {
                map.computeIfAbsent(relation.getTargetContentId(), key -> new ArrayList<>()).add(relation);
            }
        }
        return map;
    }

    private Set<String> normalizeValues(List<String> values) {
        return splitValues(values).stream()
                .map(this::normalize)
                .filter(value -> !value.isEmpty())
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    private List<String> splitValues(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .flatMap(value -> Arrays.stream(value.split(",")))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
    }

    private String normalize(String value) {
        String normalized = nullToEmpty(value)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]", "");
        return switch (normalized) {
            case "로맨스", "멜로로맨스", "爱情", "恋愛" -> "romance";
            case "스릴러", "惊悚", "スリラー" -> "thriller";
            case "코미디", "喜剧", "コメディ" -> "comedy";
            case "그룹", "组合", "グループ" -> "group";
            case "솔로", "独唱", "ソロ" -> "solo";
            default -> normalized;
        };
    }

    private String toDisplayLabel(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String normalized = value.trim().replace('_', ' ').toLowerCase(Locale.ROOT);
        return Arrays.stream(normalized.split(" "))
                .filter(part -> !part.isBlank())
                .map(part -> Character.toUpperCase(part.charAt(0)) + part.substring(1))
                .reduce((left, right) -> left + " " + right)
                .orElse("");
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private List<String> distinct(List<String> values) {
        return new ArrayList<>(new LinkedHashSet<>(values));
    }

    private record Scoring(int score, List<String> reasons) {
    }
}
