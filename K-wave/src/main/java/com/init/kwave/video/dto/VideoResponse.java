package com.init.kwave.video.dto;

import java.time.LocalDate;
import java.util.List;

public record VideoResponse(
        Integer contentId,
        String type,
        String title,
        String genre,
        LocalDate releaseDate,
        String director,
        String posterUrl,
        List<ActorResponse> actors,
        List<FamousLineResponse> famousLines
) {
}
