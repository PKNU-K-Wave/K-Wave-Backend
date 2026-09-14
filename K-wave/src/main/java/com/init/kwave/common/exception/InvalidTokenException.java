package com.init.kwave.common.exception;

// JWT 토큰이 위조·만료됐거나(서명 검증 실패), DB에 없는(로그아웃·재사용된) 토큰일 때 던진다
public class InvalidTokenException extends RuntimeException {
    public InvalidTokenException(String message) {
        super(message);
    }
}
