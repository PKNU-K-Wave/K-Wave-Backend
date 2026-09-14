package com.init.kwave.auth.dto;

// 아이디 사용 가능 여부만 담는다 (사용 중이어도 에러가 아니라 정상 응답)
public record CheckUsernameResponse(
        boolean available
) {
}
