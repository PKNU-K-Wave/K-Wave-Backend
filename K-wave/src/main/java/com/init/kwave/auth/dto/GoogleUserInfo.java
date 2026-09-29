package com.init.kwave.auth.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

// Google userinfo 응답 중 로그인에 필요한 값만 담는다
public record GoogleUserInfo(
        String sub,
        String email,
        @JsonProperty("email_verified") boolean emailVerified,
        String name
) {
}
