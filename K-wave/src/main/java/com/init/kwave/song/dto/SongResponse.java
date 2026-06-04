package com.init.kwave.song.dto;

import com.init.kwave.song.entity.Song;

import java.time.LocalDate;

public record SongResponse(
        Integer songId,
        String title,
        String albumImgUrl,
        LocalDate releaseDate,
        String featuring
) {
    public static SongResponse from(Song song) {
        return new SongResponse(
                song.getSongId(),
                song.getTitle(),
                song.getAlbumImgUrl(),
                song.getReleaseDate(),
                song.getFeaturing()
        );
    }
}