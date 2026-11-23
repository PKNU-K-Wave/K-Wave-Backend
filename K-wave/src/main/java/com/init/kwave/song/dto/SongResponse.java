package com.init.kwave.song.dto;

import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.service.SongGenreGroup;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public record SongResponse(
        Integer songId,
        Integer contentId,
        String title,
        // 실제로 보여 준 제목의 언어. 번역이 없어 한국어로 대신 보여 주면 ko
        String resolvedLanguage,
        String albumImgUrl,
        LocalDate releaseDate,
        String featuring,
        Integer artistId,
        String artistName,
        String itunesTrackId,
        // 대표 장르의 요청 언어 이름 (원본 K-Pop·팝·Pop 등을 K-POP·Pop 등으로 묶음, SongGenreGroup)
        String genre,
        String genreMain,
        String genreSub,
        String moodMain,
        Integer trackSeconds,
        String recordType,
        Integer trackPosition,
        Integer trackCount,
        Boolean isTitleTrack,
        String previewUrl,
        // Last.fm 청취자 수 (못 찾은 곡은 null)
        Integer lastfmListeners
) {
    // titles 는 곡·아티스트 contentId 별 요청 언어 번역 제목 (titleContentIds 로 모은 것). 없으면 한국어 원문을 쓴다
    public static SongResponse from(Song song, Map<Integer, String> titles, String language) {
        String translatedTitle = titles.get(song.getContent().getContentId());
        return new SongResponse(
                song.getSongId(),
                song.getContent().getContentId(),
                translatedTitle == null ? song.getTitle() : translatedTitle,
                translatedTitle == null ? SupportedLanguage.KOREAN : language,
                song.getAlbumImgUrl(),
                song.getReleaseDate(),
                song.getFeaturing(),
                song.getArtist().getArtistId(),
                titles.getOrDefault(song.getArtist().getContent().getContentId(), song.getArtist().getName()),
                song.getItunesTrackId(),
                SongGenreGroup.displayName(song.getGenre(), language),
                song.getGenreMain(),
                song.getGenreSub(),
                song.getMoodMain(),
                song.getTrackSeconds(),
                song.getRecordType(),
                song.getTrackPosition(),
                song.getTrackCount(),
                song.getIsTitleTrack(),
                song.getPreviewUrl(),
                song.getLastfmListeners()
        );
    }

    // 번역 제목을 찾아야 하는 contentId (곡과 그 아티스트)
    public static List<Integer> titleContentIds(Collection<Song> songs) {
        return songs.stream()
                .flatMap(song -> Stream.of(song.getContent().getContentId(), song.getArtist().getContent().getContentId()))
                .toList();
    }
}
