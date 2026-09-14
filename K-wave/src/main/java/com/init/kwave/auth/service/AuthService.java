package com.init.kwave.auth.service;

import com.init.kwave.auth.dto.ChangePasswordRequest;
import com.init.kwave.auth.dto.CheckUsernameResponse;
import com.init.kwave.auth.dto.FindUsernameRequest;
import com.init.kwave.auth.dto.FindUsernameResponse;
import com.init.kwave.auth.dto.LoginRequest;
import com.init.kwave.auth.dto.LoginResponse;
import com.init.kwave.auth.dto.ReissueRequest;
import com.init.kwave.auth.dto.ResetPasswordRequest;
import com.init.kwave.auth.dto.SignupRequest;
import com.init.kwave.auth.dto.SignupResponse;
import com.init.kwave.auth.entity.AppUser;
import com.init.kwave.auth.entity.EmailVerification;
import com.init.kwave.auth.entity.RefreshToken;
import com.init.kwave.auth.jwt.JwtProvider;
import com.init.kwave.auth.repository.AppUserRepository;
import com.init.kwave.auth.repository.EmailVerificationRepository;
import com.init.kwave.auth.repository.RefreshTokenRepository;
import com.init.kwave.common.exception.DuplicateResourceException;
import com.init.kwave.common.exception.InvalidCredentialsException;
import com.init.kwave.common.exception.InvalidTokenException;
import jakarta.persistence.EntityNotFoundException;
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
    private static final String FIND_ID_PURPOSE = "FIND_ID";
    private static final String RESET_PW_PURPOSE = "RESET_PW";

    private final AppUserRepository appUserRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final EmailVerificationRepository emailVerificationRepository;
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

        LoginResponse response = issueTokens(appUser.getUserId(), appUser.getUsername());
        log.info("로그인 성공: userId={}, username={}", appUser.getUserId(), appUser.getUsername());
        return response;
    }

    // 토큰재발급: refresh 토큰의 서명·만료를 검증하고, DB에 실제 저장돼 있는지 확인한 뒤
    // access+refresh 를 모두 새로 발급한다(로테이션) — 기존 refresh 는 그 자리에서 폐기한다
    @Transactional
    public LoginResponse reissue(ReissueRequest request) {
        String oldToken = request.refreshToken();

        if (!jwtProvider.isValid(oldToken)) {
            throw new InvalidTokenException("유효하지 않은 토큰입니다");
        }

        RefreshToken stored = refreshTokenRepository.findByToken(oldToken)
                .orElseThrow(() -> new InvalidTokenException("유효하지 않은 토큰입니다"));

        Integer userId = jwtProvider.getUserId(oldToken);
        String username = jwtProvider.getUsername(oldToken);

        refreshTokenRepository.delete(stored);
        LoginResponse response = issueTokens(userId, username);

        log.info("토큰 재발급: userId={}", userId);
        return response;
    }

    // 로그아웃: DB에서 refresh 토큰을 지운다. 이미 없어도(만료·중복 로그아웃) 에러 없이 넘어간다
    @Transactional
    public void logout(ReissueRequest request) {
        refreshTokenRepository.findByToken(request.refreshToken())
                .ifPresent(refreshTokenRepository::delete);
    }

    // 아이디찾기: 이메일 인증(FIND_ID 목적)을 통과한 상태여야만 동작한다.
    // 통과 기록은 확인 즉시 소진(삭제)한다 — 재사용 방지
    @Transactional
    public FindUsernameResponse findUsername(FindUsernameRequest request) {
        EmailVerification verification = emailVerificationRepository
                .findFirstByEmailAndPurposeAndVerifiedTrue(request.email(), FIND_ID_PURPOSE)
                .orElseThrow(() -> new IllegalArgumentException("이메일 인증이 필요합니다"));

        emailVerificationRepository.delete(verification);

        AppUser appUser = appUserRepository.findByEmail(request.email())
                .orElseThrow(() -> new EntityNotFoundException("가입된 계정을 찾을 수 없습니다"));

        return new FindUsernameResponse(appUser.getUsername());
    }

    // 비밀번호찾기(재설정): 이메일 인증(RESET_PW 목적)을 통과한 상태여야만 동작한다.
    // 새 비밀번호로 교체하고, 기존 로그인 세션(다른 기기 포함)을 전부 끊는다
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        EmailVerification verification = emailVerificationRepository
                .findFirstByEmailAndPurposeAndVerifiedTrue(request.email(), RESET_PW_PURPOSE)
                .orElseThrow(() -> new IllegalArgumentException("이메일 인증이 필요합니다"));

        emailVerificationRepository.delete(verification);

        AppUser appUser = appUserRepository.findByEmail(request.email())
                .orElseThrow(() -> new EntityNotFoundException("가입된 계정을 찾을 수 없습니다"));

        appUser.changePassword(passwordEncoder.encode(request.newPassword()));
        refreshTokenRepository.deleteByUserId(appUser.getUserId());

        log.info("비밀번호 재설정 완료: userId={}", appUser.getUserId());
    }

    // 비밀번호변경(로그인 상태): 현재 비밀번호를 확인한 뒤 새 비밀번호로 교체하고,
    // 유닛9(비밀번호찾기)와 같은 이유로 다른 기기의 기존 세션을 전부 끊는다
    @Transactional
    public void changePassword(Integer userId, ChangePasswordRequest request) {
        AppUser appUser = appUserRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("계정을 찾을 수 없습니다"));

        if (!passwordEncoder.matches(request.currentPassword(), appUser.getPassword())) {
            throw new InvalidCredentialsException("현재 비밀번호가 일치하지 않습니다");
        }

        appUser.changePassword(passwordEncoder.encode(request.newPassword()));
        refreshTokenRepository.deleteByUserId(userId);

        log.info("비밀번호 변경 완료: userId={}", userId);
    }

    // access+refresh 를 새로 발급하고 refresh 를 DB에 저장한다
    private LoginResponse issueTokens(Integer userId, String username) {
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
