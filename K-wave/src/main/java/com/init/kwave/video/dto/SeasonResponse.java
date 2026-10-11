package com.init.kwave.video.dto;

import java.time.LocalDate;

public record SeasonResponse(
        Integer number,
        String name,
        Integer episodes,
        LocalDate airDate
) {
}
