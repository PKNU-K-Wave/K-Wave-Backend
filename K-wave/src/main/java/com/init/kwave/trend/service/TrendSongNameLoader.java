package com.init.kwave.trend.service;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.content.service.TranslatedTitleLoader;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.trend.entity.TrendChartEntry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

// 차트 곡 중 우리 DB 곡(songId)·아티스트(artistId)와 연결된 곡의 요청 언어 곡 제목·아티스트 이름을 모은다.
// 이미 적재된 번역(스토어 공식 표기)만 쓰고 새로 번역하지 않는다. 번역이 없으면 차트 원문을 그대로 둔다
@Component
@RequiredArgsConstructor
public class TrendSongNameLoader {

    // Apple Music 합작 표기: "A & B", "A, B", "A x B", "A (feat. B)"
    private static final Pattern COLLABORATION =
            Pattern.compile("\\s&\\s|,\\s|\\s[xX×]\\s|\\bfeat\\.", Pattern.CASE_INSENSITIVE);

    private final SongRepository songRepository;
    private final ArtistRepository artistRepository;
    private final TranslatedTitleLoader translatedTitleLoader;

    public LinkedNames load(List<TrendChartEntry> entries, String language) {
        if (SupportedLanguage.KOREAN.equals(language)) {
            return LinkedNames.EMPTY;
        }
        List<Integer> songIds = entries.stream().map(TrendChartEntry::getSongId).filter(Objects::nonNull).distinct().toList();
        List<Integer> artistIds = entries.stream().map(TrendChartEntry::getArtistId).filter(Objects::nonNull).distinct().toList();
        if (songIds.isEmpty() && artistIds.isEmpty()) {
            return LinkedNames.EMPTY;
        }
        Map<Integer, Song> songs = songRepository.findAllById(songIds).stream()
                .collect(Collectors.toMap(Song::getSongId, Function.identity()));
        Map<Integer, Artist> artists = artistRepository.findAllById(artistIds).stream()
                .collect(Collectors.toMap(Artist::getArtistId, Function.identity()));

        List<Integer> contentIds = new ArrayList<>();
        songs.values().forEach(song -> contentIds.add(song.getContent().getContentId()));
        artists.values().forEach(artist -> contentIds.add(artist.getContent().getContentId()));
        Map<Integer, String> titles = translatedTitleLoader.titles(contentIds, language);
        return new LinkedNames(songs, artists, titles);
    }

    public record LinkedNames(Map<Integer, Song> songs, Map<Integer, Artist> artists, Map<Integer, String> titles) {

        private static final LinkedNames EMPTY = new LinkedNames(Map.of(), Map.of(), Map.of());

        // 연결된 곡의 번역 제목. 연결이 없거나 번역이 없으면 null
        public String songTitle(TrendChartEntry entry) {
            Song song = entry.getSongId() == null ? null : songs.get(entry.getSongId());
            return song == null ? null : titles.get(song.getContent().getContentId());
        }

        // 연결된 아티스트(iTunes 아티스트 ID 일치)의 번역 이름. 차트 표기가 A & B, A, B 같은 합작이면
        // 한 아티스트 이름으로 바꾸면 나머지가 사라지므로 원문을 유지한다 (null)
        public String artistName(TrendChartEntry entry) {
            Artist artist = entry.getArtistId() == null ? null : artists.get(entry.getArtistId());
            if (artist == null || isCollaboration(entry.getSubtitle())) {
                return null;
            }
            return titles.get(artist.getContent().getContentId());
        }

        private static boolean isCollaboration(String credit) {
            return credit != null && COLLABORATION.matcher(credit).find();
        }
    }
}
