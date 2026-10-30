package com.init.kwave.recommendation.personal;

import com.init.kwave.recommendation.dto.PersonalRecommendationResponse;
import com.init.kwave.recommendation.personal.RecommendationComposer.RecommendedItem;
import com.init.kwave.recommendation.personal.RecommendationWeights.DomainWeights;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

// 곡 후보. 장르는 장르별 점수(genre_scores)를 그대로 쓰고, 같은 가수가 몰리지 않게 한다.
// 인기 데이터가 없어 인기순은 임시로 "타이틀곡 우선, 그다음 최신" 으로 본다
@Component
@RequiredArgsConstructor
public class SongCandidateSource implements CandidateSource {

    private final SongRepository songRepository;

    @Override
    public boolean supports(RecommendationType type) {
        return type == RecommendationType.SONG;
    }

    @Override
    public List<RecommendationCandidate> loadCandidates(RecommendationType type) {
        int currentYear = LocalDate.now().getYear();
        return songRepository.findAllCandidateRows().stream().map(row -> {
            double recency = RecommendationCandidate.recency(row.releaseDate(), currentYear);
            double popularity = (Boolean.TRUE.equals(row.isTitleTrack()) ? 1 : 0) + recency;
            return new RecommendationCandidate(
                    row.contentId(),
                    RecommendationCandidate.scoredGenres(row.genreScores(), row.genreMain()),
                    0,
                    recency,
                    popularity,
                    row.artistId());
        }).toList();
    }

    @Override
    public DomainWeights weights() {
        return RecommendationWeights.MUSIC;
    }

    @Override
    public boolean spreadsGroups() {
        return true;
    }

    @Override
    public List<PersonalRecommendationResponse> toResponses(
            List<RecommendedItem> items, RecommendationType type, String language) {
        List<Integer> contentIds = items.stream().map(i -> i.candidate().contentId()).toList();
        Map<Integer, Song> songs = songRepository.findByContent_ContentIdIn(contentIds).stream()
                .collect(Collectors.toMap(s -> s.getContent().getContentId(), Function.identity()));

        return items.stream().map(item -> {
            Song song = songs.get(item.candidate().contentId());
            List<String> genres = song.getGenreMain() == null ? List.of() : List.of(song.getGenreMain());
            return PersonalRecommendationResponse.of(item, type, song.getTitle(), song.getArtist().getName(),
                    song.getAlbumImgUrl(), genres);
        }).toList();
    }
}
