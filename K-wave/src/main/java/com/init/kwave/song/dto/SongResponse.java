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
        String artistName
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
                song.getArtist().getName()
        );
    }
}
