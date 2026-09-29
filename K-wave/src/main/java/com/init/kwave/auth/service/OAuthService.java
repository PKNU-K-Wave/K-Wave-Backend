package com.init.kwave.auth.service;

import com.init.kwave.auth.client.GoogleOAuthClient;
import com.init.kwave.auth.dto.GoogleUserInfo;
import com.init.kwave.auth.dto.LoginResponse;
import com.init.kwave.auth.dto.OAuthLoginRequest;
import com.init.kwave.auth.entity.AppUser;
import com.init.kwave.auth.entity.OAuthProvider;
import com.init.kwave.auth.entity.UserOAuth;
import com.init.kwave.auth.repository.AppUserRepository;
import com.init.kwave.auth.repository.UserOAuthRepository;
import com.init.kwave.common.exception.InvalidCredentialsException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class OAuthService {

    private static final String GOOGLE_USERNAME_PREFIX = "g_";
    private static final String USERNAME_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final int USERNAME_RANDOM_LENGTH = 10;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final GoogleOAuthClient googleOAuthClient;
    private final AppUserRepository appUserRepository;
    private final UserOAuthRepository userOAuthRepository;
    private final TokenIssuer tokenIssuer;
    private final TransactionTemplate transactionTemplate;

    // Google 로그인: 외부 호출은 트랜잭션 밖에서 하고, 계정 처리와 토큰 발급만 트랜잭션으로 묶는다
    public LoginResponse loginWithGoogle(OAuthLoginRequest request) {
        GoogleUserInfo userInfo = googleOAuthClient.fetchUserInfo(request.code());
        if (!userInfo.emailVerified() || userInfo.email() == null) {
            throw new InvalidCredentialsException("인증되지 않은 Google 이메일입니다");
        }
        return transactionTemplate.execute(status -> {
            AppUser appUser = findOrCreateGoogleUser(userInfo);
            log.info("Google 로그인 성공: userId={}", appUser.getUserId());
            return tokenIssuer.issueTokens(appUser.getUserId(), appUser.getUsername());
        });
    }

    // 이미 연결된 Google 계정이면 그 사용자를, 아니면 새로 연결한 사용자를 돌려준다
    private AppUser findOrCreateGoogleUser(GoogleUserInfo userInfo) {
        return userOAuthRepository.findByProviderAndProviderUserId(OAuthProvider.GOOGLE, userInfo.sub())
                .map(link -> appUserRepository.findById(link.getUserId())
                        .orElseThrow(() -> new IllegalStateException("연결된 계정이 없습니다: userId=" + link.getUserId())))
                .orElseGet(() -> linkGoogleAccount(userInfo));
    }

    // 같은 이메일 계정이 있으면 거기에 연결하고, 없으면 소셜 전용 계정을 만들어 연결한다
    private AppUser linkGoogleAccount(GoogleUserInfo userInfo) {
        AppUser appUser = appUserRepository.findByEmail(userInfo.email())
                .orElseGet(() -> appUserRepository.save(AppUser.createSocialUser(
                        generateGoogleUsername(), resolveName(userInfo), userInfo.email())));

        userOAuthRepository.save(UserOAuth.builder()
                .userId(appUser.getUserId())
                .provider(OAuthProvider.GOOGLE)
                .providerUserId(userInfo.sub())
                .build());
        return appUser;
    }

    // 자체 가입 아이디 규칙(영문·숫자만)에 없는 밑줄을 넣어 자체 가입 아이디와 겹치지 않게 만든다
    private String generateGoogleUsername() {
        StringBuilder username = new StringBuilder(GOOGLE_USERNAME_PREFIX);
        for (int i = 0; i < USERNAME_RANDOM_LENGTH; i++) {
            username.append(USERNAME_CHARS.charAt(RANDOM.nextInt(USERNAME_CHARS.length())));
        }
        return username.toString();
    }

    // Google 이름이 비어 있으면 이메일 앞부분을 이름으로 쓴다
    private String resolveName(GoogleUserInfo userInfo) {
        if (userInfo.name() == null || userInfo.name().isBlank()) {
            return userInfo.email().substring(0, userInfo.email().indexOf('@'));
        }
        return userInfo.name();
    }
}
