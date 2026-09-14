package com.init.kwave.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.common.response.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

// 인증이 필요한 경로에 토큰 없이(또는 무효한 토큰으로) 접근했을 때 401 JSON으로 응답한다.
// 이 시점은 컨트롤러 이전(시큐리티 필터 단)이라 GlobalExceptionHandler 가 개입할 수 없어 별도로 처리한다
@Component
@RequiredArgsConstructor
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException
    ) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(
                ErrorResponse.of("UNAUTHORIZED", "인증이 필요합니다")));
    }
}
