package com.init.kwave.auth.controller;

import com.init.kwave.auth.dto.SendCodeRequest;
import com.init.kwave.auth.dto.VerifyCodeRequest;
import com.init.kwave.auth.service.EmailService;
import com.init.kwave.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "이메일 인증", description = "인증 메일 발송과 코드 확인")
@RequestMapping("/api/v1/auth/email")
@RequiredArgsConstructor
public class EmailController {

    private final EmailService emailService;

    // 이메일 인증코드 발송: 아이디찾기·비밀번호찾기에서 공용으로 사용한다
    @PostMapping("/send-code")
    public ResponseEntity<ApiResponse<Void>> sendCode(@Valid @RequestBody SendCodeRequest request) {
        emailService.sendCode(request.email(), request.purpose());
        return ResponseEntity.ok(ApiResponse.ok(null, "인증코드를 발송했습니다"));
    }

    // 이메일 인증코드 확인: 성공하면 1회용으로 소진된다
    @PostMapping("/verify-code")
    public ResponseEntity<ApiResponse<Void>> verifyCode(@Valid @RequestBody VerifyCodeRequest request) {
        emailService.verifyCode(request.email(), request.code(), request.purpose());
        return ResponseEntity.ok(ApiResponse.ok(null, "인증이 완료되었습니다"));
    }
}
