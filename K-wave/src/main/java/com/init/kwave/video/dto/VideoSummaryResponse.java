package com.init.kwave.video.dto;

import java.time.LocalDate;
import java.util.List;

public record VideoSummaryResponse(
        Integer contentId,
        String type,
        String title,
        String description,
        LocalDate releaseDate,
        String director,
        String posterUrl,
        List<String> genres,
        List<Integer> relatedContentIds
) {
}
