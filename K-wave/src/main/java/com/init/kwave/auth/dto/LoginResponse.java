package com.init.kwave.auth.dto;

public record LoginResponse(
        String accessToken,
        String refreshToken
) {
}
