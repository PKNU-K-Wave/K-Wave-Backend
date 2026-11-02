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
// 인기 데이터가 없어 인기순은 임시로 "발표 곡 수(track_total) 많은 순" 으로 본다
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
        int maxTracks = artists.stream()
                .map(Artist::getTrackTotal).filter(t -> t != null && t > 0)
                .mapToInt(Integer::intValue).max().orElse(1);
        int currentYear = LocalDate.now().getYear();

        return artists.stream().map(a -> new RecommendationCandidate(
                a.getContent().getContentId(),
                RecommendationCandidate.evenGenres(splitGenres(a.getGenres())),
                0,
                RecommendationCandidate.recency(a.getDebutYear(), currentYear),
                a.getTrackTotal() == null ? 0 : (double) a.getTrackTotal() / maxTracks,
                null
        )).toList();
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
