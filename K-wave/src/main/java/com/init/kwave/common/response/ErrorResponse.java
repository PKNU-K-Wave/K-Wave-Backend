package com.init.kwave.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 에러 발생 시 내려주는 응답 포맷.
 * 에러 코드(code), 사람이 읽을 메시지(message), 발생 시각(timestamp),
 * 검증 실패 시 필드별 상세(fieldErrors)를 담는다. HTTP 상태코드와 함께 단독으로 반환된다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        String code,
        String message,
        LocalDateTime timestamp,
        Map<String, String> fieldErrors
) {

    // 코드와 메시지만으로 에러 응답을 생성한다 (시각은 현재 시각으로 자동 설정)
    public static ErrorResponse of(String code, String message) {
        return new ErrorResponse(code, message, LocalDateTime.now(), null);
    }

    // 필드별 검증 오류까지 포함한 에러 응답을 생성한다
    public static ErrorResponse of(String code, String message, Map<String, String> fieldErrors) {
        return new ErrorResponse(code, message, LocalDateTime.now(), fieldErrors);
    }
}
