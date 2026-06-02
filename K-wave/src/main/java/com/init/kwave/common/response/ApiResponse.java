package com.init.kwave.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 모든 API 응답을 감싸는 공통 래퍼.
 * 성공/실패 여부(success), 실제 데이터(data), 부가 메시지(message)를 일관된 구조로 내려준다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        T data,
        String message
) {

    // 데이터만 담아 성공 응답을 생성한다
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null);
    }

    // 데이터와 메시지를 함께 담아 성공 응답을 생성한다
    public static <T> ApiResponse<T> ok(T data, String message) {
        return new ApiResponse<>(true, data, message);
    }

    // 메시지만 담아 실패 응답을 생성한다 (예외 처리에서 사용)
    public static <T> ApiResponse<T> error(String message) {
        return new ApiResponse<>(false, null, message);
    }
}
