package com.init.kwave.recommendation.personal;

import com.init.kwave.common.util.ImageUrls;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.recommendation.dto.PersonalRecommendationResponse;
import com.init.kwave.recommendation.personal.RecommendationComposer.RecommendedItem;
import com.init.kwave.recommendation.personal.RecommendationWeights.DomainWeights;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.repository.VideoRepository;
import com.init.kwave.video.repository.VideoSpecifications;
import com.init.kwave.video.service.VideoBatchLoader;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.init.kwave.recommendation.personal.RecommendationWeights.POPULARITY_VOTE_FLOOR;
import static com.init.kwave.recommendation.personal.RecommendationWeights.QUALITY_VOTE_FLOOR;

// 영화·드라마 후보. 장르는 공통 장르 코드, 평점 신뢰도와 출시일 최신성을 쓴다
@Component
@RequiredArgsConstructor
public class VideoCandidateSource implements CandidateSource {

    private static final String POPULAR_EXCLUDED_GENRE = "DOCUMENTARY";
    private static final double EXCLUDED_POPULARITY = -1;

    private final VideoRepository videoRepository;
    private final VideoBatchLoader videoBatchLoader;

    @Override
    public boolean supports(RecommendationType type) {
        return type == RecommendationType.MOVIE || type == RecommendationType.DRAMA;
    }

    @Override
    public List<RecommendationCandidate> loadCandidates(RecommendationType type) {
        List<Video> videos = videoRepository.findAll(VideoSpecifications.hasType(type.name()));
        List<Integer> contentIds = videos.stream().map(Video::getContentId).toList();
        Map<Integer, List<String>> genreCodes = videoBatchLoader.genreCodes(contentIds);

        // 투표 수 보정에 쓰는 전체 평균 평점
        double meanRating = videos.stream()
                .filter(v -> v.getVoteAverage() != null && v.getVoteCount() != null && v.getVoteCount() > 0)
                .mapToDouble(v -> v.getVoteAverage().doubleValue())
                .average().orElse(0);
        int currentYear = LocalDate.now().getYear();

        return videos.stream().map(v -> {
            Double average = v.getVoteAverage() == null ? null : v.getVoteAverage().doubleValue();
            List<String> codes = genreCodes.getOrDefault(v.getContentId(), List.of());
            // 인기 랭킹(/videos/top)과 같이 다큐멘터리는 인기순·탐색 자리에서 뺀다 (취향 자리는 그대로)
            double popularity = codes.contains(POPULAR_EXCLUDED_GENRE)
                    ? EXCLUDED_POPULARITY
                    : RecommendationCandidate.weightedRating(average, v.getVoteCount(), meanRating, POPULARITY_VOTE_FLOOR);
            return new RecommendationCandidate(
                    v.getContentId(),
                    RecommendationCandidate.evenGenres(codes),
                    RecommendationCandidate.weightedRating(average, v.getVoteCount(), meanRating, QUALITY_VOTE_FLOOR),
                    RecommendationCandidate.recency(v.getReleaseDate(), currentYear),
                    popularity,
                    null);
        }).toList();
    }

    @Override
    public DomainWeights weights() {
        return RecommendationWeights.VIDEO;
    }

    @Override
    public List<PersonalRecommendationResponse> toResponses(
            List<RecommendedItem> items, RecommendationType type, String language) {
        List<Integer> contentIds = items.stream().map(i -> i.candidate().contentId()).toList();
        Map<Integer, Video> videos = videoRepository.findByContentIdIn(contentIds).stream()
                .collect(Collectors.toMap(Video::getContentId, Function.identity()));
        Map<Integer, ContentTranslation> translations = videoBatchLoader.translations(contentIds, language);
        Map<Integer, List<String>> genreCodes = videoBatchLoader.genreCodes(contentIds);

        return items.stream().map(item -> {
            Integer contentId = item.candidate().contentId();
            Video video = videos.get(contentId);
            ContentTranslation translation = translations.get(contentId);
            String title = translation != null ? translation.getTitle() : video.getTitle();
            return PersonalRecommendationResponse.of(item, type, title, null,
                    ImageUrls.posterThumb(video.getPosterUrl()), genreCodes.getOrDefault(contentId, List.of()));
        }).toList();
    }
}
