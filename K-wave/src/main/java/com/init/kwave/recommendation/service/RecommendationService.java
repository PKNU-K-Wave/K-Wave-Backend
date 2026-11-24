package com.init.kwave.recommendation.service;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.common.util.ImageUrls;
import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRecommendationRow;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.video.dto.RelatedContentResponse;
import com.init.kwave.video.dto.SharedActorResponse;
import com.init.kwave.video.entity.GenreCode;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.GenreCodeRepository;
import com.init.kwave.video.repository.VideoRecommendationRow;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.service.RelatedVideoService;
import com.init.kwave.video.service.VideoBatchLoader;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

// 카테고리·취향 태그로 영상·곡·아티스트를 추천한다.
// 점수와 정렬은 필요한 컬럼만 읽은 후보(프로젝션)로 하고, 상위 limit 개만 엔티티를 읽어 요청 언어 응답으로 만든다.
// (곡 1만4천여 건을 엔티티로 읽으면 요청 1번에 약 19MB 를 받아 응답이 1초를 넘었음, #110)
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecommendationService {

    private static final int MAX_LIMIT = 20;
    private static final String DEFAULT_LANGUAGE = "en";
    // 점수가 같으면 투표가 충분한 작품 → 평점 → 제목 순 (투표 몇 표로 평점이 튀는 작품이 위로 오지 않게)
    private static final int VOTE_FLOOR = 30;
    // 태그·제목 비교 키에서 글자·숫자가 아닌 문자를 지운다 (후보 수만큼 불리므로 한 번만 컴파일)
    private static final Pattern NON_LETTER_OR_DIGIT = Pattern.compile("[^\\p{L}\\p{N}]");
    private static final Comparator<Candidate> RANKING =
            Comparator.comparingInt(Candidate::score).reversed()
                    .thenComparing(c -> c.voteCount() != null && c.voteCount() >= VOTE_FLOOR, Comparator.reverseOrder())
                    .thenComparing(Candidate::voteAverage, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(Candidate::title, String.CASE_INSENSITIVE_ORDER);

    private final VideoRepository videoRepository;
    private final SongRepository songRepository;
    private final ArtistRepository artistRepository;
    private final ContentRelationRepository contentRelationRepository;
    private final RelatedVideoService relatedVideoService;
    private final VideoBatchLoader videoBatchLoader;
    private final GenreCodeRepository genreCodeRepository;
    private final TranslatedTitleLoader translatedTitleLoader;

    public List<RecommendationResponse> recommend(List<String> categories, List<String> preferredTags, int requestedLimit) {
        return recommend(categories, preferredTags, requestedLimit, null, DEFAULT_LANGUAGE);
    }

    // contentId 를 주면 그 영상과 같은 배우가 나온 작품을, 아무 조건도 없으면 영상 인기작을 추천한다.
    // 제목·장르·설명·추천 이유는 language 로 (번역이 없으면 원문)
    public List<RecommendationResponse> recommend(
            List<String> categories,
            List<String> preferredTags,
            int requestedLimit,
            Integer contentId,
            String language
    ) {
        String lang = language == null || language.isBlank() ? DEFAULT_LANGUAGE : language;
        int limit = Math.max(1, Math.min(requestedLimit, MAX_LIMIT));
        if (contentId != null) {
            return relatedRecommendations(contentId, limit, lang);
        }
        Set<String> normalizedCategories = normalizeValues(categories);
        List<PreferredTag> tags = preferredTags(splitValues(preferredTags));
        if (normalizedCategories.isEmpty() && tags.isEmpty()) {
            normalizedCategories = Set.of("video");
        }

        boolean includeAllForTagSearch = normalizedCategories.isEmpty();
        List<Candidate> candidates = new ArrayList<>();
        if (includeAllForTagSearch || includesVideo(normalizedCategories)) {
            candidates.addAll(videoCandidates(normalizedCategories, tags));
        }
        if (includeAllForTagSearch || includesSongs(normalizedCategories)) {
            candidates.addAll(songCandidates(tags));
        }
        if (includeAllForTagSearch || includesArtists(normalizedCategories)) {
            candidates.addAll(artistCandidates(tags));
        }

        List<Candidate> top = candidates.stream()
                .filter(candidate -> candidate.score() > 0)
                .filter(candidate -> tags.isEmpty() || candidate.scoring().tagMatched())
                .sorted(RANKING)
                .limit(limit)
                .toList();
        return toResponses(top, lang);
    }

    // 영상과 같은 배우가 나온 작품을 관련도 순으로 추천한다. 영상이 아니면 404
    private List<RecommendationResponse> relatedRecommendations(Integer contentId, int limit, String language) {
        if (!videoRepository.existsById(contentId)) {
            throw new EntityNotFoundException("Video not found: " + contentId);
        }
        return relatedVideoService.getRelated(contentId, language, PageRequest.of(0, limit)).getContent().stream()
                .map(item -> toRelatedRecommendation(item, language))
                .toList();
    }

    private RecommendationResponse toRelatedRecommendation(RelatedContentResponse item, String language) {
        List<String> actorNames = item.sharedActors().stream().map(SharedActorResponse::name).toList();
        return new RecommendationResponse(
                "video-" + item.contentId(),
                item.type().toLowerCase(Locale.ROOT),
                item.contentId(),
                item.contentId(),
                item.title(),
                RecommendationTexts.videoType(item.type(), language),
                item.posterUrl(),
                item.posterThumbUrl(),
                List.of("K-Video", RecommendationTexts.titleCase(item.type())),
                RecommendationTexts.sharedActors(String.join(", ", actorNames), language),
                7 + actorNames.size() * 4,
                actorNames.stream().limit(3).toList(),
                null,
                null
        );
    }

    // 취향 태그 선택지: 영상은 장르 이름, 곡·아티스트는 Group/Solo. 카테고리 자체를 나타내는 고정 태그(K-Video, Drama 등)는 넣지 않는다.
    // language 가 없으면 원본 장르 이름 그대로 (프론트에 저장된 취향 태그 호환), 있으면 요청 언어 장르 이름
    // (영어 장르 Drama 가 종류 태그 Drama 와 이름이 같아도 빠지지 않게 이름으로 거르지 않는다)
    public List<String> availableTags(List<String> categories, String language) {
        Set<String> selected = normalizeValues(categories);
        String genreLanguage = language == null || language.isBlank() ? SupportedLanguage.KOREAN : language;
        List<String> tags = new ArrayList<>();
        if (includesVideo(selected)) {
            List<Integer> contentIds = videoRows(selected).stream().map(VideoRecommendationRow::contentId).toList();
            videoBatchLoader.genres(contentIds, genreLanguage).values().forEach(tags::addAll);
        }
        if (includesSongs(selected) || includesArtists(selected)) {
            Set<Integer> artistIds = includesArtists(selected) ? null : new HashSet<>(songRepository.findDistinctArtistIds());
            artistRepository.findAll().stream()
                    .filter(artist -> artistIds == null || artistIds.contains(artist.getArtistId()))
                    .forEach(artist -> tags.add(groupTag(artist.getIsGroup())));
        }
        return tags.stream()
                .filter(tag -> !normalize(tag).isBlank())
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    private List<Candidate> videoCandidates(Set<String> categories, List<PreferredTag> preferredTags) {
        List<VideoRecommendationRow> videos = videoRows(categories);
        List<Integer> contentIds = videos.stream().map(VideoRecommendationRow::contentId).toList();
        // 매칭은 원본 장르 이름과 공통 장르 코드로 한다 (요청 언어 이름은 상위 결과에만 붙인다)
        Map<Integer, List<String>> genreMap = videoBatchLoader.genres(contentIds, SupportedLanguage.KOREAN);
        Map<Integer, List<String>> codeMap = videoBatchLoader.genreCodes(contentIds);
        Set<Integer> connected = connectedContentIds(contentIds);

        return videos.stream().map(video -> {
            Integer contentId = video.contentId();
            List<String> tags = new ArrayList<>(List.of("K-Video", RecommendationTexts.titleCase(video.type())));
            tags.addAll(genreMap.getOrDefault(contentId, List.of()));
            Scoring scoring = score(tags, codeMap.getOrDefault(contentId, List.of()),
                    video.title() + " " + nullToEmpty(video.director()), preferredTags, "K-Video",
                    connected.contains(contentId));
            return Candidate.ofVideo(video, scoring);
        }).toList();
    }

    private List<Candidate> songCandidates(List<PreferredTag> preferredTags) {
        // 곡은 모두 아티스트와 이어져 있어 연관 콘텐츠로 본다 (기존 점수 기준 유지)
        return songRepository.findAllRecommendationRows().stream().map(song -> {
            Scoring scoring = score(List.of("K-POP", "Song", groupTag(song.isGroup())), List.of(),
                    song.title() + " " + song.artistName() + " " + nullToEmpty(song.featuring()),
                    preferredTags, "K-POP", true);
            return Candidate.ofSong(song, scoring);
        }).toList();
    }

    private List<Candidate> artistCandidates(List<PreferredTag> preferredTags) {
        Set<Integer> artistIdsWithSongs = new HashSet<>(songRepository.findDistinctArtistIds());
        return artistRepository.findAll().stream().map(artist -> {
            Scoring scoring = score(List.of("K-POP", "Idol", groupTag(artist.getIsGroup())), List.of(),
                    artist.getName() + " " + nullToEmpty(artist.getFandomName()), preferredTags, "K-POP",
                    artistIdsWithSongs.contains(artist.getArtistId()));
            return Candidate.ofArtist(artist, scoring);
        }).toList();
    }

    // 취향 태그가 후보 태그와 같거나(대소문자·기호 무시) 같은 공통 장르 코드를 가리키면 +4, 제목 등에 들어 있으면 +1
    private Scoring score(List<String> candidateTags, List<String> genreCodes, String searchableText,
                          List<PreferredTag> preferredTags, String categoryReason, boolean connected) {
        int score = 7;
        List<Reason> reasons = new ArrayList<>();
        reasons.add(Reason.text(categoryReason));
        boolean tagMatched = false;

        Set<String> normalizedCandidateTags = normalizeValues(candidateTags);
        String normalizedText = normalize(searchableText + " " + String.join(" ", candidateTags));
        for (PreferredTag tag : preferredTags) {
            List<String> matchedCodes = tag.genreCodes().stream().filter(genreCodes::contains).toList();
            if (normalizedCandidateTags.contains(tag.key()) || !matchedCodes.isEmpty()) {
                score += 4;
                tagMatched = true;
                reasons.add(new Reason(tag.text(), matchedCodes.isEmpty() ? null : matchedCodes.get(0), false));
            } else if (normalizedText.contains(tag.key())) {
                score += 1;
                reasons.add(Reason.text(tag.text()));
            }
        }
        if (connected) {
            score += 2;
            reasons.add(Reason.CONNECTED);
        }
        return new Scoring(score, reasons, tagMatched);
    }

    // 상위 후보만 요청 언어 응답으로 만든다 (제목 번역·장르 이름을 한 번에 조회)
    private List<RecommendationResponse> toResponses(List<Candidate> top, String language) {
        if (top.isEmpty()) {
            return List.of();
        }
        // 상위 결과만 엔티티로 읽는다 (포스터·앨범 이미지·공개일·콘텐츠 ID 등 응답에만 필요한 값)
        List<Integer> videoIds = top.stream().filter(c -> c.video() != null).map(c -> c.video().contentId()).toList();
        List<Integer> songIds = top.stream().filter(c -> c.song() != null).map(c -> c.song().songId()).toList();
        Map<Integer, Video> videos = videoIds.isEmpty() ? Map.of() : videoRepository.findByContentIdIn(videoIds).stream()
                .collect(Collectors.toMap(Video::getContentId, Function.identity()));
        Map<Integer, Song> songs = songIds.isEmpty() ? Map.of() : songRepository.findBySongIdIn(songIds).stream()
                .collect(Collectors.toMap(Song::getSongId, Function.identity()));

        List<Integer> titleIds = new ArrayList<>(videoIds);
        songs.values().forEach(song -> {
            titleIds.add(song.getContent().getContentId());
            titleIds.add(song.getArtist().getContent().getContentId());
        });
        top.stream().filter(c -> c.artist() != null).forEach(c -> titleIds.add(c.artist().getContent().getContentId()));
        Map<Integer, String> titles = translatedTitleLoader.titles(titleIds, language);
        Map<Integer, List<String>> genres = videoBatchLoader.genres(videoIds, language);
        Map<String, String> genreNames = genreNames(top, language);

        // 후보를 읽은 뒤 엔티티를 다시 읽기 전에 지워진 영상·곡은 건너뛴다
        return top.stream()
                .filter(candidate -> candidate.video() == null || videos.containsKey(candidate.video().contentId()))
                .filter(candidate -> candidate.song() == null || songs.containsKey(candidate.song().songId()))
                .map(candidate -> {
                    List<String> reasons = candidate.scoring().reasons().stream()
                            .map(reason -> reason.display(language, genreNames))
                            .distinct()
                            .limit(3)
                            .toList();
                    if (candidate.video() != null) {
                        return videoResponse(candidate, videos.get(candidate.video().contentId()), titles, genres, reasons, language);
                    }
                    if (candidate.song() != null) {
                        return songResponse(candidate, songs.get(candidate.song().songId()), titles, reasons, language);
                    }
                    return artistResponse(candidate, titles, reasons, language);
                })
                .toList();
    }

    private RecommendationResponse videoResponse(Candidate candidate, Video video, Map<Integer, String> titles,
                                                 Map<Integer, List<String>> genres, List<String> reasons, String language) {
        Integer contentId = video.getContentId();
        String type = candidate.video().type();
        String title = titles.getOrDefault(contentId, video.getTitle());
        String subtitle = RecommendationTexts.videoType(type, language)
                + (video.getReleaseDate() == null ? "" : " | " + video.getReleaseDate().getYear());
        List<String> tags = new ArrayList<>(List.of("K-Video", RecommendationTexts.titleCase(type)));
        tags.addAll(genres.getOrDefault(contentId, List.of()));
        return new RecommendationResponse(
                "video-" + contentId,
                type.toLowerCase(Locale.ROOT),
                contentId,
                contentId,
                title,
                subtitle,
                video.getPosterUrl(),
                ImageUrls.posterThumb(video.getPosterUrl()),
                distinct(tags),
                RecommendationTexts.videoDescription(title, language),
                candidate.score(),
                reasons,
                video.getVoteAverage(),
                video.getVoteCount()
        );
    }

    private RecommendationResponse songResponse(Candidate candidate, Song song, Map<Integer, String> titles,
                                                List<String> reasons, String language) {
        Artist artist = song.getArtist();
        Integer contentId = song.getContent().getContentId();
        String title = titles.getOrDefault(contentId, song.getTitle());
        String artistName = titles.getOrDefault(artist.getContent().getContentId(), artist.getName());
        return new RecommendationResponse(
                "song-" + song.getSongId(),
                "song",
                song.getSongId(),
                contentId,
                title,
                artistName,
                song.getAlbumImgUrl(),
                ImageUrls.posterThumb(song.getAlbumImgUrl()),
                List.of("K-POP", "Song", groupTag(artist.getIsGroup())),
                RecommendationTexts.songDescription(title, artistName, language),
                candidate.score(),
                reasons,
                null,
                null
        );
    }

    private RecommendationResponse artistResponse(Candidate candidate, Map<Integer, String> titles,
                                                  List<String> reasons, String language) {
        Artist artist = candidate.artist();
        String name = titles.getOrDefault(artist.getContent().getContentId(), artist.getName());
        return new RecommendationResponse(
                "artist-" + artist.getArtistId(),
                "idol",
                artist.getArtistId(),
                artist.getContent().getContentId(),
                name,
                RecommendationTexts.artistKind(Boolean.TRUE.equals(artist.getIsGroup()), language),
                artist.getRepImgUrl(),
                ImageUrls.posterThumb(artist.getRepImgUrl()),
                List.of("K-POP", "Idol", groupTag(artist.getIsGroup())),
                RecommendationTexts.artistDescription(name, language),
                candidate.score(),
                reasons,
                null,
                null
        );
    }

    // 상위 결과의 추천 이유에 쓰인 장르 코드의 요청 언어 이름 (취향 태그를 다른 언어로 저장했어도 요청 언어로 보여 준다)
    private Map<String, String> genreNames(List<Candidate> top, String language) {
        boolean hasGenreReason = top.stream()
                .flatMap(candidate -> candidate.scoring().reasons().stream())
                .anyMatch(reason -> reason.genreCode() != null);
        if (!hasGenreReason) {
            return Map.of();
        }
        return genreCodeRepository.findAll().stream()
                .collect(Collectors.toMap(GenreCode::getCode, code -> code.nameFor(language)));
    }

    // 취향 태그마다 비교 키와 가리키는 공통 장르 코드를 구한다.
    // 어느 언어 장르 이름(드라마·Drama·ドラマ·剧情)이든, 원본 장르 이름(SF/판타지)이든 같은 코드로 모인다
    private List<PreferredTag> preferredTags(List<String> tags) {
        if (tags.isEmpty()) {
            return List.of();
        }
        Map<String, Set<String>> codesByKey = new HashMap<>();
        for (GenreCode code : genreCodeRepository.findAll()) {
            for (String name : List.of(code.getCode(), code.getNameKo(), code.getNameEn(), code.getNameJa(), code.getNameZh())) {
                codesByKey.computeIfAbsent(normalize(name), key -> new LinkedHashSet<>()).add(code.getCode());
            }
        }
        genreCodeRepository.findGenreNameCodes().forEach(row ->
                codesByKey.computeIfAbsent(normalize(row.getGenreName()), key -> new LinkedHashSet<>()).add(row.getCode()));

        return tags.stream()
                .map(tag -> new PreferredTag(tag, normalize(tag), List.copyOf(codesByKey.getOrDefault(normalize(tag), Set.of()))))
                .filter(tag -> !tag.key().isEmpty())
                .toList();
    }

    // 요청 종류(영화·드라마)에 맞는 영상 후보 (필요한 컬럼만)
    private List<VideoRecommendationRow> videoRows(Set<String> categories) {
        return videoRepository.findAllRecommendationRows().stream()
                .filter(video -> matchesRequestedVideoType(video.type(), categories))
                .toList();
    }

    private boolean matchesRequestedVideoType(String type, Set<String> categories) {
        if (categories.isEmpty() || categories.contains("video") || categories.contains("kvideo")) {
            return true;
        }
        return categories.contains(normalize(type));
    }

    private static String groupTag(Boolean isGroup) {
        return Boolean.TRUE.equals(isGroup) ? "Group" : "Solo";
    }

    private boolean includesVideo(Set<String> categories) {
        return categories.stream().anyMatch(value ->
                value.equals("video") || value.equals("kvideo") || value.equals("movie") || value.equals("drama"));
    }

    private boolean includesSongs(Set<String> categories) {
        return categories.stream().anyMatch(value -> value.equals("kpop") || value.equals("song"));
    }

    private boolean includesArtists(Set<String> categories) {
        return categories.stream().anyMatch(value ->
                value.equals("kpop") || value.equals("idol") || value.equals("artist"));
    }

    // 다른 콘텐츠와 연관관계가 있는 contentId (source/target 양방향).
    // 점수에는 연관 여부만 쓰므로 연관관계 4만여 건을 엔티티로 읽지 않고 ID 만 받는다 (#110)
    private Set<Integer> connectedContentIds(Collection<Integer> contentIds) {
        if (contentIds.isEmpty()) {
            return Set.of();
        }
        Set<Integer> connected = new HashSet<>(contentRelationRepository.findSourceContentIdsIn(contentIds));
        connected.addAll(contentRelationRepository.findTargetContentIdsIn(contentIds));
        return connected;
    }

    private Set<String> normalizeValues(List<String> values) {
        return splitValues(values).stream()
                .map(RecommendationService::normalize)
                .filter(value -> !value.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static List<String> splitValues(List<String> values) {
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

    private static String normalize(String value) {
        String normalized = NON_LETTER_OR_DIGIT.matcher(nullToEmpty(value).toLowerCase(Locale.ROOT)).replaceAll("");
        return switch (normalized) {
            case "로맨스", "멜로로맨스", "爱情", "恋愛" -> "romance";
            case "스릴러", "惊悚", "スリラー" -> "thriller";
            case "코미디", "喜剧", "コメディ" -> "comedy";
            case "그룹", "组合", "グループ" -> "group";
            case "솔로", "独唱", "ソロ" -> "solo";
            default -> normalized;
        };
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static List<String> distinct(List<String> values) {
        return new ArrayList<>(new LinkedHashSet<>(values));
    }

    // 요청한 취향 태그: 화면에 보낸 원문, 비교 키(소문자·기호 제거), 가리키는 공통 장르 코드 (장르가 아니면 빈 목록)
    private record PreferredTag(String text, String key, List<String> genreCodes) {
    }

    // 추천 이유 하나. 장르로 맞은 태그는 genreCode 의 요청 언어 이름으로, 연관 콘텐츠는 고정 문구로 보여 준다
    private record Reason(String text, String genreCode, boolean connected) {

        private static final Reason CONNECTED = new Reason(null, null, true);

        static Reason text(String text) {
            return new Reason(text, null, false);
        }

        String display(String language, Map<String, String> genreNames) {
            if (connected) {
                return RecommendationTexts.connected(language);
            }
            return genreCode == null ? text : genreNames.getOrDefault(genreCode, text);
        }
    }

    private record Scoring(int score, List<Reason> reasons, boolean tagMatched) {
    }

    // 추천 후보: 점수 계산용 원본 하나와 점수 (영상·곡·아티스트 중 하나만 채운다).
    // 영상·곡은 필요한 컬럼만 읽은 행, 아티스트는 400여 팀이라 엔티티 그대로
    private record Candidate(VideoRecommendationRow video, SongRecommendationRow song, Artist artist, Scoring scoring) {

        static Candidate ofVideo(VideoRecommendationRow video, Scoring scoring) {
            return new Candidate(video, null, null, scoring);
        }

        static Candidate ofSong(SongRecommendationRow song, Scoring scoring) {
            return new Candidate(null, song, null, scoring);
        }

        static Candidate ofArtist(Artist artist, Scoring scoring) {
            return new Candidate(null, null, artist, scoring);
        }

        int score() {
            return scoring.score();
        }

        Integer voteCount() {
            return video == null ? null : video.voteCount();
        }

        BigDecimal voteAverage() {
            return video == null ? null : video.voteAverage();
        }

        String title() {
            return Objects.requireNonNullElse(
                    video != null ? video.title() : song != null ? song.title() : artist.getName(), "");
        }
    }
}
