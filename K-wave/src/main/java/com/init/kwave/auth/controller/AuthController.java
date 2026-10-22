package com.init.kwave.auth.controller;

import com.init.kwave.auth.dto.ChangePasswordRequest;
import com.init.kwave.auth.dto.CheckUsernameResponse;
import com.init.kwave.auth.dto.FindUsernameRequest;
import com.init.kwave.auth.dto.FindUsernameResponse;
import com.init.kwave.auth.dto.LoginRequest;
import com.init.kwave.auth.dto.LoginResponse;
import com.init.kwave.auth.dto.OAuthLoginRequest;
import com.init.kwave.auth.dto.ReissueRequest;
import com.init.kwave.auth.dto.ResetPasswordRequest;
import com.init.kwave.auth.dto.SignupRequest;
import com.init.kwave.auth.dto.SignupResponse;
import com.init.kwave.auth.service.AuthService;
import com.init.kwave.auth.service.OAuthService;
import com.init.kwave.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "인증", description = "회원가입·로그인·토큰·비밀번호")
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Validated
public class AuthController {

    private final AuthService authService;
    private final OAuthService oAuthService;

    // 회원가입: 아이디·이메일 중복 확인 후 계정을 생성한다
    @PostMapping("/signup")
    public ResponseEntity<ApiResponse<SignupResponse>> signup(@Valid @RequestBody SignupRequest request) {
        SignupResponse response = authService.signup(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "회원가입이 완료되었습니다"));
    }

    // 아이디 중복 확인: 이미 사용 중이어도 에러가 아니라 available=false 로 응답한다
    @GetMapping("/check-username")
    public ResponseEntity<ApiResponse<CheckUsernameResponse>> checkUsername(
            @RequestParam
            @Pattern(regexp = "^[a-zA-Z0-9]{4,20}$", message = "아이디는 영문/숫자 4~20자여야 합니다")
            String username
    ) {
        return ResponseEntity.ok(ApiResponse.ok(authService.checkUsername(username)));
    }

    // 로그인: 성공 시 access+refresh 토큰을 발급한다
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
        LoginResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.ok(response, "로그인되었습니다"));
    }

    // Google 로그인: 프론트가 받은 인가 코드로 로그인(첫 로그인이면 가입·연결)하고 토큰을 발급한다
    @PostMapping("/oauth/google")
    public ResponseEntity<ApiResponse<LoginResponse>> loginWithGoogle(@Valid @RequestBody OAuthLoginRequest request) {
        LoginResponse response = oAuthService.loginWithGoogle(request);
        return ResponseEntity.ok(ApiResponse.ok(response, "로그인되었습니다"));
    }

    // 토큰재발급: refresh 토큰을 검증하고 access+refresh 를 모두 새로 발급한다(로테이션)
    @PostMapping("/reissue")
    public ResponseEntity<ApiResponse<LoginResponse>> reissue(@Valid @RequestBody ReissueRequest request) {
        LoginResponse response = authService.reissue(request);
        return ResponseEntity.ok(ApiResponse.ok(response, "토큰이 재발급되었습니다"));
    }

    // 로그아웃: DB에서 refresh 토큰을 지운다 (요청 바디 모양이 같아 ReissueRequest 재사용)
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(@Valid @RequestBody ReissueRequest request) {
        authService.logout(request);
        return ResponseEntity.ok(ApiResponse.ok(null, "로그아웃되었습니다"));
    }

    // 아이디찾기: 이메일 인증(FIND_ID)을 통과한 상태여야 동작한다
    @PostMapping("/find-username")
    public ResponseEntity<ApiResponse<FindUsernameResponse>> findUsername(
            @Valid @RequestBody FindUsernameRequest request
    ) {
        FindUsernameResponse response = authService.findUsername(request);
        return ResponseEntity.ok(ApiResponse.ok(response, "아이디를 찾았습니다"));
    }

    // 비밀번호찾기(재설정): 이메일 인증(RESET_PW)을 통과한 상태여야 동작한다
    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.ok(null, "비밀번호가 재설정되었습니다"));
    }

    // 비밀번호변경(로그인 상태): Bearer 토큰이 필요하다. userId 는 JwtAuthenticationFilter 가 심어둔 인증정보에서 꺼낸다
    @SecurityRequirement(name = "bearerAuth")
    @PatchMapping("/password")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            @AuthenticationPrincipal Integer userId,
            @Valid @RequestBody ChangePasswordRequest request
    ) {
        authService.changePassword(userId, request);
        return ResponseEntity.ok(ApiResponse.ok(null, "비밀번호가 변경되었습니다"));
    }
}
