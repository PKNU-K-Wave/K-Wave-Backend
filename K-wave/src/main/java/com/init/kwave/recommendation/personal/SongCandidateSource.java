package com.init.kwave.recommendation.personal;

import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.recommendation.dto.PersonalRecommendationResponse;
import com.init.kwave.recommendation.personal.RecommendationComposer.RecommendedItem;
import com.init.kwave.recommendation.personal.RecommendationWeights.DomainWeights;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.repository.SongCandidateRow;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

// 곡 후보. 장르는 장르별 점수(genre_scores)를 그대로 쓰고, 같은 가수가 몰리지 않게 한다.
// 인기는 Last.fm 청취자 수를 로그로 0~1 에 맞춘 값이다. OST 는 일반 곡보다 청취자가 훨씬 적어
// (최고 17만 vs 128만) 같은 기준이면 인기 목록에 거의 안 나오므로 OST 끼리 따로 맞춘다
@Component
@RequiredArgsConstructor
public class SongCandidateSource implements CandidateSource {

    // 영상 → OST 곡 관계 (OstCsvImportService 가 만든다)
    private static final String OST_RELATION = "OST_OF";

    private final SongRepository songRepository;
    private final ContentRelationRepository contentRelationRepository;
    private final TranslatedTitleLoader translatedTitleLoader;

    @Override
    public boolean supports(RecommendationType type) {
        return type == RecommendationType.SONG;
    }

    @Override
    public List<RecommendationCandidate> loadCandidates(RecommendationType type) {
        int currentYear = LocalDate.now().getYear();
        List<SongCandidateRow> rows = songRepository.findAllCandidateRows();
        Set<Integer> ostIds = contentRelationRepository.findByRelationType(OST_RELATION).stream()
                .map(ContentRelation::getTargetContentId)
                .collect(Collectors.toSet());
        int maxSongListeners = maxListeners(rows, ostIds, false);
        int maxOstListeners = maxListeners(rows, ostIds, true);

        return rows.stream().map(row -> {
            boolean ost = ostIds.contains(row.contentId());
            double popularity = popularity(row, ost ? maxOstListeners : maxSongListeners);
            return new RecommendationCandidate(
                    row.contentId(),
                    RecommendationCandidate.scoredGenres(row.genreScores(), row.genreMain()),
                    popularity,
                    RecommendationCandidate.recency(row.releaseDate(), currentYear),
                    popularity,
                    row.artistId());
        }).toList();
    }

    // 청취자 수를 0~1 로. Last.fm 에서 못 찾은 곡은 타이틀곡만 조금 준다
    static double popularity(SongCandidateRow row, int maxListeners) {
        if (row.lastfmListeners() == null) {
            return Boolean.TRUE.equals(row.isTitleTrack()) ? RecommendationWeights.UNMATCHED_TITLE_TRACK_POPULARITY : 0;
        }
        return RecommendationCandidate.logScale(row.lastfmListeners(), maxListeners);
    }

    private static int maxListeners(List<SongCandidateRow> rows, Set<Integer> ostIds, boolean ost) {
        return rows.stream()
                .filter(row -> ostIds.contains(row.contentId()) == ost && row.lastfmListeners() != null)
                .mapToInt(SongCandidateRow::lastfmListeners)
                .max().orElse(0);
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
        // 곡 제목·가수 이름은 요청 언어 번역, 없으면 한국어 원문
        Map<Integer, String> titles = translatedTitleLoader.titles(SongResponse.titleContentIds(songs.values()), language);

        return items.stream().map(item -> {
            Song song = songs.get(item.candidate().contentId());
            List<String> genres = song.getGenreMain() == null ? List.of() : List.of(song.getGenreMain());
            String title = titles.getOrDefault(song.getContent().getContentId(), song.getTitle());
            String artistName = titles.getOrDefault(song.getArtist().getContent().getContentId(), song.getArtist().getName());
            return PersonalRecommendationResponse.of(item, type, title, artistName, song.getAlbumImgUrl(), genres);
        }).toList();
    }
}
