package com.init.kwave.common.exception;

// 이미 존재하는 리소스(아이디·이메일 등)를 다시 만들려 할 때 던진다
public class DuplicateResourceException extends RuntimeException {
    public DuplicateResourceException(String message) {
        super(message);
    }
}
