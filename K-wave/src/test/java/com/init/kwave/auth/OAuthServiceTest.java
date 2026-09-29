package com.init.kwave.auth;

import com.init.kwave.auth.client.GoogleOAuthClient;
import com.init.kwave.auth.dto.GoogleUserInfo;
import com.init.kwave.auth.dto.LoginResponse;
import com.init.kwave.auth.dto.OAuthLoginRequest;
import com.init.kwave.auth.entity.AppUser;
import com.init.kwave.auth.entity.OAuthProvider;
import com.init.kwave.auth.entity.UserOAuth;
import com.init.kwave.auth.repository.AppUserRepository;
import com.init.kwave.auth.repository.UserOAuthRepository;
import com.init.kwave.auth.service.OAuthService;
import com.init.kwave.auth.service.TokenIssuer;
import com.init.kwave.common.exception.InvalidCredentialsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OAuthServiceTest {

    private static final String CODE = "auth-code";
    private static final String SUB = "google-sub-123";
    private static final String EMAIL = "user@gmail.com";
    private static final LoginResponse TOKENS = new LoginResponse("access", "refresh");

    @Mock
    private GoogleOAuthClient googleOAuthClient;
    @Mock
    private AppUserRepository appUserRepository;
    @Mock
    private UserOAuthRepository userOAuthRepository;
    @Mock
    private TokenIssuer tokenIssuer;

    private OAuthService oAuthService;

    @BeforeEach
    void setUp() {
        TransactionTemplate transactionTemplate = new TransactionTemplate(mock(PlatformTransactionManager.class));
        oAuthService = new OAuthService(googleOAuthClient, appUserRepository, userOAuthRepository,
                tokenIssuer, transactionTemplate);
    }

    // 이미 연결된 Google 계정: 새로 만들지 않고 그 사용자로 토큰을 발급한다

    @Test
    void loginWithGoogle_linkedAccount_issuesTokensForLinkedUser() {
        AppUser user = userWithId(1, "kwaveuser");
        when(googleOAuthClient.fetchUserInfo(CODE)).thenReturn(verifiedUserInfo("홍길동"));
        when(userOAuthRepository.findByProviderAndProviderUserId(OAuthProvider.GOOGLE, SUB))
                .thenReturn(Optional.of(UserOAuth.builder().userId(1).provider(OAuthProvider.GOOGLE).providerUserId(SUB).build()));
        when(appUserRepository.findById(1)).thenReturn(Optional.of(user));
        when(tokenIssuer.issueTokens(1, "kwaveuser")).thenReturn(TOKENS);

        LoginResponse response = oAuthService.loginWithGoogle(new OAuthLoginRequest(CODE));

        assertThat(response).isEqualTo(TOKENS);
        verify(userOAuthRepository, never()).save(any());
        verify(appUserRepository, never()).save(any());
    }

    // 같은 이메일로 가입한 기존 계정: 계정은 그대로 두고 Google 연결만 추가한다

    @Test
    void loginWithGoogle_existingEmail_linksToExistingUser() {
        AppUser user = userWithId(2, "localuser");
        when(googleOAuthClient.fetchUserInfo(CODE)).thenReturn(verifiedUserInfo("홍길동"));
        when(userOAuthRepository.findByProviderAndProviderUserId(OAuthProvider.GOOGLE, SUB)).thenReturn(Optional.empty());
        when(appUserRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(tokenIssuer.issueTokens(2, "localuser")).thenReturn(TOKENS);

        oAuthService.loginWithGoogle(new OAuthLoginRequest(CODE));

        UserOAuth savedLink = captureSavedLink();
        assertThat(savedLink.getUserId()).isEqualTo(2);
        assertThat(savedLink.getProviderUserId()).isEqualTo(SUB);
        verify(appUserRepository, never()).save(any());
    }

    // 처음 보는 사용자: 비밀번호 없는 소셜 계정을 만들고 Google 연결을 추가한다

    @Test
    void loginWithGoogle_newUser_createsSocialUserAndLink() {
        when(googleOAuthClient.fetchUserInfo(CODE)).thenReturn(verifiedUserInfo("홍길동"));
        when(userOAuthRepository.findByProviderAndProviderUserId(OAuthProvider.GOOGLE, SUB)).thenReturn(Optional.empty());
        when(appUserRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(appUserRepository.save(any(AppUser.class))).thenAnswer(invocation -> {
            AppUser saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "userId", 3);
            return saved;
        });
        when(tokenIssuer.issueTokens(any(), any())).thenReturn(TOKENS);

        oAuthService.loginWithGoogle(new OAuthLoginRequest(CODE));

        ArgumentCaptor<AppUser> userCaptor = ArgumentCaptor.forClass(AppUser.class);
        verify(appUserRepository).save(userCaptor.capture());
        AppUser created = userCaptor.getValue();
        assertThat(created.getUsername()).matches("^g_[a-z0-9]{10}$");
        assertThat(created.getPassword()).isNull();
        assertThat(created.getName()).isEqualTo("홍길동");
        assertThat(captureSavedLink().getUserId()).isEqualTo(3);
    }

    // Google 이름이 비어 있으면 이메일 앞부분을 이름으로 쓴다

    @Test
    void loginWithGoogle_blankName_usesEmailLocalPart() {
        when(googleOAuthClient.fetchUserInfo(CODE)).thenReturn(verifiedUserInfo(" "));
        when(userOAuthRepository.findByProviderAndProviderUserId(OAuthProvider.GOOGLE, SUB)).thenReturn(Optional.empty());
        when(appUserRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(appUserRepository.save(any(AppUser.class))).thenAnswer(invocation -> invocation.getArgument(0));

        oAuthService.loginWithGoogle(new OAuthLoginRequest(CODE));

        ArgumentCaptor<AppUser> userCaptor = ArgumentCaptor.forClass(AppUser.class);
        verify(appUserRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getName()).isEqualTo("user");
    }

    // 이메일이 인증되지 않은 Google 계정은 거부하고 DB를 건드리지 않는다

    @Test
    void loginWithGoogle_unverifiedEmail_throwsUnauthorized() {
        when(googleOAuthClient.fetchUserInfo(CODE)).thenReturn(new GoogleUserInfo(SUB, EMAIL, false, "홍길동"));

        assertThatThrownBy(() -> oAuthService.loginWithGoogle(new OAuthLoginRequest(CODE)))
                .isInstanceOf(InvalidCredentialsException.class);
        verifyNoInteractions(userOAuthRepository, appUserRepository, tokenIssuer);
    }

    // Google 호출이 실패하면 401 예외가 그대로 전달되고 DB를 건드리지 않는다

    @Test
    void loginWithGoogle_googleFailure_throwsUnauthorized() {
        when(googleOAuthClient.fetchUserInfo(CODE)).thenThrow(new InvalidCredentialsException("Google 인증에 실패했습니다"));

        assertThatThrownBy(() -> oAuthService.loginWithGoogle(new OAuthLoginRequest(CODE)))
                .isInstanceOf(InvalidCredentialsException.class);
        verifyNoInteractions(userOAuthRepository, appUserRepository, tokenIssuer);
    }

    private GoogleUserInfo verifiedUserInfo(String name) {
        return new GoogleUserInfo(SUB, EMAIL, true, name);
    }

    private AppUser userWithId(Integer userId, String username) {
        AppUser user = AppUser.builder().username(username).password("hash").name("홍길동").email(EMAIL).build();
        ReflectionTestUtils.setField(user, "userId", userId);
        return user;
    }

    private UserOAuth captureSavedLink() {
        ArgumentCaptor<UserOAuth> linkCaptor = ArgumentCaptor.forClass(UserOAuth.class);
        verify(userOAuthRepository).save(linkCaptor.capture());
        return linkCaptor.getValue();
    }
}
