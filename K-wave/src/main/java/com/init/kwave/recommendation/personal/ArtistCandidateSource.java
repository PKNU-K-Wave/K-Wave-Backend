package com.init.kwave.recommendation.personal;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.recommendation.dto.PersonalRecommendationResponse;
import com.init.kwave.recommendation.personal.RecommendationComposer.RecommendedItem;
import com.init.kwave.recommendation.personal.RecommendationWeights.DomainWeights;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

// 아티스트 후보. 장르는 genres(쉼표 구분)를 같은 비중으로 나누고, 데뷔 연도로 최신성을 본다.
// 인기는 Last.fm 상위 5곡 평균 청취자 수를 로그로 0~1 에 맞춘 값이다 (못 찾으면 0)
@Component
@RequiredArgsConstructor
public class ArtistCandidateSource implements CandidateSource {

    private final ArtistRepository artistRepository;
    private final TranslatedTitleLoader translatedTitleLoader;

    @Override
    public boolean supports(RecommendationType type) {
        return type == RecommendationType.ARTIST;
    }

    @Override
    public List<RecommendationCandidate> loadCandidates(RecommendationType type) {
        List<Artist> artists = artistRepository.findAll();
        int maxListeners = artists.stream()
                .map(Artist::getLastfmListeners).filter(l -> l != null)
                .mapToInt(Integer::intValue).max().orElse(0);
        int currentYear = LocalDate.now().getYear();

        return artists.stream().map(a -> {
            double popularity = RecommendationCandidate.logScale(a.getLastfmListeners(), maxListeners);
            return new RecommendationCandidate(
                    a.getContent().getContentId(),
                    RecommendationCandidate.evenGenres(splitGenres(a.getGenres())),
                    popularity,
                    RecommendationCandidate.recency(a.getDebutYear(), currentYear),
                    popularity,
                    null);
        }).toList();
    }

    @Override
    public DomainWeights weights() {
        return RecommendationWeights.MUSIC;
    }

    @Override
    public List<PersonalRecommendationResponse> toResponses(
            List<RecommendedItem> items, RecommendationType type, String language) {
        Map<Integer, Artist> artists = artistRepository.findAll().stream()
                .collect(Collectors.toMap(a -> a.getContent().getContentId(), Function.identity()));
        // 아티스트 이름은 요청 언어 번역, 없으면 한국어 원문
        Map<Integer, String> names = translatedTitleLoader.titles(
                items.stream().map(i -> i.candidate().contentId()).toList(), language);

        return items.stream().map(item -> {
            Artist artist = artists.get(item.candidate().contentId());
            String name = names.getOrDefault(item.candidate().contentId(), artist.getName());
            return PersonalRecommendationResponse.of(item, type, name, null,
                    artist.getRepImgUrl(), splitGenres(artist.getGenres()));
        }).toList();
    }

    // "K-Pop, Dance" → [K-Pop, Dance]
    static List<String> splitGenres(String genres) {
        if (genres == null || genres.isBlank()) {
            return List.of();
        }
        return Arrays.stream(genres.split(","))
                .map(String::trim)
                .filter(g -> !g.isEmpty())
                .distinct()
                .toList();
    }
}
