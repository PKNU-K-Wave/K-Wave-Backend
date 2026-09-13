package com.init.kwave.recommendation.service;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.GenreRepository;
import com.init.kwave.video.repository.VideoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecommendationService {

    private static final int MAX_LIMIT = 20;

    private final VideoRepository videoRepository;
    private final GenreRepository genreRepository;
    private final SongRepository songRepository;
    private final ArtistRepository artistRepository;
    private final ContentRelationRepository contentRelationRepository;

    public List<RecommendationResponse> recommend(
            List<String> categories,
            List<String> preferredTags,
            int requestedLimit
    ) {
        Set<String> normalizedCategories = normalizeValues(categories);
        List<String> tags = splitValues(preferredTags);
        if (normalizedCategories.isEmpty() && tags.isEmpty()) {
            return List.of();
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

        int limit = Math.max(1, Math.min(requestedLimit, MAX_LIMIT));
        return candidates.stream()
                .filter(candidate -> candidate.score() > 0)
                .filter(candidate -> tags.isEmpty() || candidate.tags().stream()
                        .anyMatch(tag -> normalizeValues(tags).contains(normalize(tag))))
                .sorted(Comparator.comparingInt(RecommendationResponse::score)
                        .reversed()
                        .thenComparing(RecommendationResponse::title, String.CASE_INSENSITIVE_ORDER))
                .limit(limit)
                .toList();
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
        return videoRepository.findAll().stream()
                .filter(video -> matchesRequestedVideoType(video, categories))
                .map(video -> toVideoRecommendation(video, preferredTags))
                .toList();
    }

    private RecommendationResponse toVideoRecommendation(Video video, List<String> preferredTags) {
        Integer contentId = video.getContentId();
        String type = video.getContent().getSubcategory().getCode();
        List<ContentRelation> relations = contentRelationRepository.findAllByContentId(contentId);
        List<String> candidateTags = new ArrayList<>();
        candidateTags.add("K-Video");
        candidateTags.add(toDisplayLabel(type));
        genreRepository.findAllByContentId(contentId)
                .forEach(genre -> candidateTags.add(genre.getName()));
        addRelationTags(candidateTags, relations);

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
                distinct(candidateTags),
                video.getTitle() + " is selected from the K-Video catalog based on your preferences.",
                scoring.score(),
                scoring.reasons()
        );
    }

    private List<RecommendationResponse> songRecommendations(List<String> preferredTags) {
        return songRepository.findAll().stream()
                .map(song -> toSongRecommendation(song, preferredTags))
                .toList();
    }

    private RecommendationResponse toSongRecommendation(Song song, List<String> preferredTags) {
        Artist artist = song.getArtist();
        Integer contentId = song.getContent().getContentId();
        List<ContentRelation> relations = contentRelationRepository.findAllByContentId(contentId);
        List<String> candidateTags = new ArrayList<>(List.of(
                "K-POP",
                "Song",
                Boolean.TRUE.equals(artist.getIsGroup()) ? "Group" : "Solo"
        ));
        addRelationTags(candidateTags, relations);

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
                distinct(candidateTags),
                song.getTitle() + " connects you with " + artist.getName() + " and the K-POP catalog.",
                scoring.score(),
                scoring.reasons()
        );
    }

    private List<RecommendationResponse> artistRecommendations(List<String> preferredTags) {
        return artistRepository.findAll().stream()
                .map(artist -> toArtistRecommendation(artist, preferredTags))
                .toList();
    }

    private RecommendationResponse toArtistRecommendation(Artist artist, List<String> preferredTags) {
        boolean isGroup = Boolean.TRUE.equals(artist.getIsGroup());
        List<Song> songs = songRepository.findByArtistArtistId(artist.getArtistId());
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
                !songs.isEmpty()
        );

        return new RecommendationResponse(
                "artist-" + artist.getArtistId(),
                "idol",
                artist.getArtistId(),
                artist.getContent().getContentId(),
                artist.getName(),
                isGroup ? "K-POP group" : "K-POP artist",
                artist.getRepImgUrl(),
                distinct(candidateTags),
                artist.getName() + " is selected from the K-POP artist catalog based on your preferences.",
                scoring.score(),
                scoring.reasons()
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

    private void addRelationTags(List<String> candidateTags, List<ContentRelation> relations) {
        relations.stream()
                .map(ContentRelation::getRelationType)
                .filter(type -> type != null && !type.isBlank())
                .forEach(type -> candidateTags.add(toDisplayLabel(type)));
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
