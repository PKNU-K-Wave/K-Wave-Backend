package com.init.kwave.favorite.dto;

import jakarta.validation.constraints.NotNull;

public record FavoriteRequest(
        @NotNull Integer contentId
) {
}
