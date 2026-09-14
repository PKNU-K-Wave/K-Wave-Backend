package com.init.kwave.common.exception;

// 로그인 실패(아이디 없음·비밀번호 불일치)를 하나로 뭉뚱그려 던진다.
// 아이디 존재 여부가 노출되지 않도록 항상 같은 메시지로 응답한다.
public class InvalidCredentialsException extends RuntimeException {
    public InvalidCredentialsException(String message) {
        super(message);
    }
}
