package com.init.kwave.auth.service;

import com.init.kwave.auth.dto.CheckUsernameResponse;
import com.init.kwave.auth.dto.LoginRequest;
import com.init.kwave.auth.dto.LoginResponse;
import com.init.kwave.auth.dto.SignupRequest;
import com.init.kwave.auth.dto.SignupResponse;
import com.init.kwave.auth.entity.AppUser;
import com.init.kwave.auth.entity.RefreshToken;
import com.init.kwave.auth.jwt.JwtProvider;
import com.init.kwave.auth.repository.AppUserRepository;
import com.init.kwave.auth.repository.RefreshTokenRepository;
import com.init.kwave.common.exception.DuplicateResourceException;
import com.init.kwave.common.exception.InvalidCredentialsException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthService {

    private static final String INVALID_CREDENTIALS_MESSAGE = "아이디 또는 비밀번호가 틀렸습니다";

    private final AppUserRepository appUserRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;

    // 회원가입: 아이디·이메일 중복을 확인하고 비밀번호를 해시해 저장한다
    @Transactional
    public SignupResponse signup(SignupRequest request) {
        if (appUserRepository.existsByUsername(request.username())) {
            throw new DuplicateResourceException("이미 사용 중인 아이디입니다: " + request.username());
        }
        if (appUserRepository.existsByEmail(request.email())) {
            throw new DuplicateResourceException("이미 사용 중인 이메일입니다: " + request.email());
        }

        AppUser appUser = appUserRepository.save(AppUser.builder()
                .username(request.username())
                .password(passwordEncoder.encode(request.password()))
                .name(request.name())
                .email(request.email())
                .build());

        log.info("회원가입 완료: userId={}, username={}", appUser.getUserId(), appUser.getUsername());
        return SignupResponse.from(appUser);
    }

    // 아이디 사용 가능 여부를 확인한다 (이미 사용 중이어도 에러가 아니라 available=false 로 응답)
    public CheckUsernameResponse checkUsername(String username) {
        boolean available = !appUserRepository.existsByUsername(username);
        return new CheckUsernameResponse(available);
    }

    // 로그인: 아이디로 계정을 찾아 비밀번호를 확인하고 access+refresh 토큰을 발급한다.
    // 아이디 없음과 비번 불일치를 구분하지 않고 같은 메시지로 401을 던진다 (계정 존재 여부 비노출)
    @Transactional
    public LoginResponse login(LoginRequest request) {
        AppUser appUser = appUserRepository.findByUsername(request.username())
                .orElseThrow(() -> new InvalidCredentialsException(INVALID_CREDENTIALS_MESSAGE));

        if (!passwordEncoder.matches(request.password(), appUser.getPassword())) {
            throw new InvalidCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        String accessToken = jwtProvider.createAccessToken(appUser.getUserId(), appUser.getUsername());
        String refreshToken = jwtProvider.createRefreshToken(appUser.getUserId(), appUser.getUsername());

        refreshTokenRepository.save(RefreshToken.builder()
                .userId(appUser.getUserId())
                .token(refreshToken)
                .expiresAt(LocalDateTime.now().plus(Duration.ofMillis(jwtProvider.getRefreshTokenExpirationMs())))
                .build());

        log.info("로그인 성공: userId={}, username={}", appUser.getUserId(), appUser.getUsername());
        return new LoginResponse(accessToken, refreshToken);
    }
}
