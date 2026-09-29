package com.init.kwave.auth.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.init.kwave.auth.dto.GoogleUserInfo;
import com.init.kwave.common.exception.InvalidCredentialsException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;

// Google 인가 코드를 access token 으로 바꾸고, 그 토큰으로 사용자 정보를 조회한다
@Slf4j
@Component
public class GoogleOAuthClient {

    private static final String TOKEN_URI = "https://oauth2.googleapis.com/token";
    private static final String USERINFO_URI = "https://openidconnect.googleapis.com/v1/userinfo";
    private static final String AUTH_FAILED_MESSAGE = "Google 인증에 실패했습니다";

    private final RestClient client;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;

    // redirect-uri 는 요청으로 받지 않고 설정값으로 고정한다 (조작된 redirect 로 code 가 새는 것 방지)
    public GoogleOAuthClient(
            @Value("${oauth.google.client-id:}") String clientId,
            @Value("${oauth.google.client-secret:}") String clientSecret,
            @Value("${oauth.google.redirect-uri:}") String redirectUri
    ) {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.client = RestClient.builder().requestFactory(factory).build();
    }

    // 인가 코드로 Google 사용자 정보를 가져온다. Google 쪽 실패는 전부 401 로 바꾼다
    public GoogleUserInfo fetchUserInfo(String code) {
        if (clientId.isBlank() || clientSecret.isBlank() || redirectUri.isBlank()) {
            throw new IllegalStateException("Google OAuth 설정(oauth.google.*)이 없습니다");
        }
        try {
            return requestUserInfo(exchangeCodeForAccessToken(code));
        } catch (RestClientException e) {
            log.warn("Google OAuth 호출 실패: {}", e.getMessage());
            throw new InvalidCredentialsException(AUTH_FAILED_MESSAGE);
        }
    }

    // 인가 코드를 Google access token 으로 교환한다
    private String exchangeCodeForAccessToken(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("redirect_uri", redirectUri);
        form.add("grant_type", "authorization_code");

        JsonNode response = client.post().uri(TOKEN_URI)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JsonNode.class);
        if (response == null || !response.hasNonNull("access_token")) {
            throw new InvalidCredentialsException(AUTH_FAILED_MESSAGE);
        }
        return response.get("access_token").asText();
    }

    // Google access token 으로 사용자 정보를 조회한다
    private GoogleUserInfo requestUserInfo(String accessToken) {
        GoogleUserInfo userInfo = client.get().uri(USERINFO_URI)
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(GoogleUserInfo.class);
        if (userInfo == null || userInfo.sub() == null) {
            throw new InvalidCredentialsException(AUTH_FAILED_MESSAGE);
        }
        return userInfo;
    }
}
