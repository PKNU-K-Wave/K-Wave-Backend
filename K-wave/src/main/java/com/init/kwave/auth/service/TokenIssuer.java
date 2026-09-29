package com.init.kwave.auth.service;

import com.init.kwave.auth.dto.LoginResponse;
import com.init.kwave.auth.entity.RefreshToken;
import com.init.kwave.auth.jwt.JwtProvider;
import com.init.kwave.auth.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

// 로그인 방식(아이디·소셜)에 상관없이 access+refresh 토큰을 발급한다
@Component
@RequiredArgsConstructor
public class TokenIssuer {

    private final JwtProvider jwtProvider;
    private final RefreshTokenRepository refreshTokenRepository;

    // access+refresh 를 새로 발급하고 refresh 를 DB에 저장한다
    public LoginResponse issueTokens(Integer userId, String username) {
        String accessToken = jwtProvider.createAccessToken(userId, username);
        String refreshToken = jwtProvider.createRefreshToken(userId, username);

        refreshTokenRepository.save(RefreshToken.builder()
                .userId(userId)
                .token(refreshToken)
                .expiresAt(LocalDateTime.now().plus(Duration.ofMillis(jwtProvider.getRefreshTokenExpirationMs())))
                .build());

        return new LoginResponse(accessToken, refreshToken);
    }
}
