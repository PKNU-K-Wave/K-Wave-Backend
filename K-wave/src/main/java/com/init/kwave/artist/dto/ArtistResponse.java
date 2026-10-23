package com.init.kwave.artist.dto;

import com.init.kwave.artist.entity.Artist;

public record ArtistResponse(
        Integer artistId,
        Integer contentId,
        String name,
        Boolean isGroup,
        String repImgUrl,
        String fandomName,
        String instagramUrl,
        String itunesId,
        String generation,
        Integer debutYear,
        String agency,
        String genres,
        String description,
        String fandomCulture,
        Integer trackTotal
) {
    public static ArtistResponse from(Artist artist) {
        return new ArtistResponse(
                artist.getArtistId(),
                artist.getContent().getContentId(),
                artist.getName(),
                artist.getIsGroup(),
                artist.getRepImgUrl(),
                artist.getFandomName(),
                artist.getInstagramUrl(),
                artist.getItunesId(),
                artist.getGeneration(),
                artist.getDebutYear(),
                artist.getAgency(),
                artist.getGenres(),
                artist.getDescription(),
                artist.getFandomCulture(),
                artist.getTrackTotal()
        );
    }
}
