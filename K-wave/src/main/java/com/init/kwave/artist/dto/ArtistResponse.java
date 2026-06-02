package com.init.kwave.artist.dto;

import com.init.kwave.artist.entity.Artist;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ArtistResponse {

    private Integer artistId;
    private String name;
    private Boolean isGroup;
    private String repImgUrl;
    private String fandomName;
    private String instagramUrl;

    public static ArtistResponse from(Artist artist) {
        return ArtistResponse.builder()
                .artistId(artist.getArtistId())
                .name(artist.getName())
                .isGroup(artist.getIsGroup())
                .repImgUrl(artist.getRepImgUrl())
                .fandomName(artist.getFandomName())
                .instagramUrl(artist.getInstagramUrl())
                .build();
    }
}