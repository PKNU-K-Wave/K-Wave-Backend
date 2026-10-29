package com.init.kwave.song.dto;

import com.init.kwave.song.entity.Song;

import java.time.LocalDate;

public record SongResponse(
        Integer songId,
        Integer contentId,
        String title,
        String albumImgUrl,
        LocalDate releaseDate,
        String featuring,
        Integer artistId,
        String artistName,
        String itunesTrackId,
        String genre,
        String genreMain,
        String genreSub,
        String moodMain,
        Integer trackSeconds,
        String recordType,
        Integer trackPosition,
        Integer trackCount,
        Boolean isTitleTrack,
        String previewUrl
) {
    public static SongResponse from(Song song) {
        return new SongResponse(
                song.getSongId(),
                song.getContent().getContentId(),
                song.getTitle(),
                song.getAlbumImgUrl(),
                song.getReleaseDate(),
                song.getFeaturing(),
                song.getArtist().getArtistId(),
                song.getArtist().getName(),
                song.getItunesTrackId(),
                song.getGenre(),
                song.getGenreMain(),
                song.getGenreSub(),
                song.getMoodMain(),
                song.getTrackSeconds(),
                song.getRecordType(),
                song.getTrackPosition(),
                song.getTrackCount(),
                song.getIsTitleTrack(),
                song.getPreviewUrl()
        );
    }
}
