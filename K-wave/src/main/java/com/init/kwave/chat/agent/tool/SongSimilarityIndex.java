package com.init.kwave.chat.agent.tool;

import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.song.repository.SongScoreRow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 비슷한 곡 찾기. 곡마다 분위기 점수 5개와 장르 점수 7개(k_music_genre.csv, V7)가 있어 이 점수가 가까운 곡을 고른다.
 * 분위기 이름 하나(mood_main)로만 고르면 서랍처럼 sad 0.96·calm 0.95·romantic 0.92 로 거의 같은 곡은 한 칸에 몰려 비슷한지 알 수 없다.
 * 곡 1만 5천 건의 점수와 OST 연결을 처음 쓸 때 메모리에 올린다 (FamousLineIndex 와 같은 방식).
 */
@Component
@RequiredArgsConstructor
class SongSimilarityIndex {

    static final List<String> MOODS = List.of("happy", "sad", "calm", "intense", "romantic");
    static final List<String> GENRES = List.of("Dance", "Ballad", "Hip-Hop", "R&B", "Rock", "Indie", "Other");
    // 장르 점수는 분위기보다 덜 본다 (같은 분위기의 다른 장르 곡도 비슷하다고 느끼므로)
    static final double GENRE_WEIGHT = 0.5;

    private final SongRepository songs;
    private final ContentRelationRepository relations;
    private volatile Map<Integer, Entry> entries;

    /** 고른 곡. ostOf 는 이 곡이 OST 로 나온 영상 contentId */
    record Match(Integer songId, Integer contentId, Set<Integer> ostOf, double distance) {
    }

    private record Entry(Integer songId, Integer contentId, String sameSongKey, double[] vector, Set<Integer> ostOf) {
    }

    /** 이 곡이 점수를 가지고 있는지 (없으면 비슷한 곡을 찾을 수 없다) */
    boolean hasScores(Integer songId) {
        return entries().containsKey(songId);
    }

    /**
     * 점수가 가까운 곡 순으로 limit 개. 기준 곡, 같은 가수의 같은 제목 곡(다른 앨범에 실린 같은 곡),
     * 기준 곡이 OST 로 나온 영상의 곡은 뺀다. 한 영상에서는 한 곡만 고른다 (같은 드라마 곡이 몰리지 않게)
     */
    List<Match> similar(Integer songId, boolean ostOnly, int limit) {
        Map<Integer, Entry> all = entries();
        Entry base = all.get(songId);
        if (base == null) {
            return List.of();
        }
        Set<Integer> usedVideos = new HashSet<>(base.ostOf());
        Set<String> usedSongs = new HashSet<>(Set.of(base.sameSongKey()));
        List<Match> candidates = new ArrayList<>();
        for (Entry entry : all.values()) {
            if (entry.songId().equals(songId) || ostOnly && entry.ostOf().isEmpty()) {
                continue;
            }
            candidates.add(new Match(entry.songId(), entry.contentId(), entry.ostOf(), distance(base.vector(), entry.vector())));
        }
        candidates.sort(Comparator.comparingDouble(Match::distance).thenComparing(Match::songId));
        List<Match> picked = new ArrayList<>();
        for (Match match : candidates) {
            Entry entry = all.get(match.songId());
            if (usedSongs.contains(entry.sameSongKey()) || match.ostOf().stream().anyMatch(usedVideos::contains)) {
                continue;
            }
            picked.add(match);
            usedSongs.add(entry.sameSongKey());
            usedVideos.addAll(match.ostOf());
            if (picked.size() >= limit) {
                break;
            }
        }
        return picked;
    }

    private Map<Integer, Entry> entries() {
        Map<Integer, Entry> loaded = entries;
        if (loaded == null) {
            synchronized (this) {
                if (entries == null) {
                    Map<Integer, Set<Integer>> ostOf = new HashMap<>();
                    for (ContentRelation relation : relations.findByRelationType("OST_OF")) {
                        ostOf.computeIfAbsent(relation.getTargetContentId(), key -> new HashSet<>()).add(relation.getSourceContentId());
                    }
                    Map<Integer, Entry> all = new HashMap<>();
                    for (SongScoreRow row : songs.findAllScoreRows()) {
                        double[] vector = vector(row.moodScores(), row.genreScores());
                        if (vector != null) {
                            all.put(row.songId(), new Entry(row.songId(), row.contentId(), row.artistId() + ":" + titleKey(row.title()),
                                    vector, Set.copyOf(ostOf.getOrDefault(row.contentId(), Set.of()))));
                        }
                    }
                    entries = Map.copyOf(all);
                }
                loaded = entries;
            }
        }
        return loaded;
    }

    /** 분위기 5개 + 장르 7개 × 가중치. 둘 중 하나라도 없으면 null (비교하지 않음) */
    static double[] vector(Map<String, Double> moodScores, Map<String, Double> genreScores) {
        if (moodScores == null || moodScores.isEmpty() || genreScores == null || genreScores.isEmpty()) {
            return null;
        }
        double[] vector = new double[MOODS.size() + GENRES.size()];
        for (int i = 0; i < MOODS.size(); i++) {
            vector[i] = value(moodScores.get(MOODS.get(i)));
        }
        for (int i = 0; i < GENRES.size(); i++) {
            vector[MOODS.size() + i] = GENRE_WEIGHT * value(genreScores.get(GENRES.get(i)));
        }
        return vector;
    }

    static double distance(double[] a, double[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            double d = a[i] - b[i];
            sum += d * d;
        }
        return Math.sqrt(sum);
    }

    // 같은 곡 판별용 제목: 대소문자·띄어쓰기·문장부호를 무시
    static String titleKey(String title) {
        return Normalizer.normalize(title == null ? "" : title, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private static double value(Double score) {
        return score == null ? 0 : score;
    }
}
