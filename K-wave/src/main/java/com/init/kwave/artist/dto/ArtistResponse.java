package com.init.kwave.artist.dto;

import com.init.kwave.artist.entity.Artist;

public record ArtistResponse(
        Integer artistId,
        String name,
        Boolean isGroup,
        String repImgUrl,
        String fandomName,
        String instagramUrl
) {
    public static ArtistResponse from(Artist artist) {
        return new ArtistResponse(
                artist.getArtistId(),
                artist.getName(),
                artist.getIsGroup(),
                artist.getRepImgUrl(),
                artist.getFandomName(),
                artist.getInstagramUrl()
        );
    }
}