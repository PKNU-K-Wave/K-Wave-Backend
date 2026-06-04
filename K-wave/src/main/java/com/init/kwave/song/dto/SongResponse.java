package com.init.kwave.song.dto;

import com.init.kwave.song.entity.Song;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;

@Getter
@Builder
public class SongResponse {

    private Integer songId;
    private String title;
    private String albumImgUrl;
    private LocalDate releaseDate;
    private String featuring;

    public static SongResponse from(Song song) {
        return SongResponse.builder()
                .songId(song.getSongId())
                .title(song.getTitle())
                .albumImgUrl(song.getAlbumImgUrl())
                .releaseDate(song.getReleaseDate())
                .featuring(song.getFeaturing())
                .build();
    }
}